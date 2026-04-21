package org.jim.aichatservice.marketplace;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.marketplace.dto.*;
import org.jim.aichatservice.mcp.McpServerConfigService;
import org.jim.aichatservice.mcp.dto.McpServerCreateRequest;
import org.jim.aichatservice.skills.UserSkillService;
import org.jim.aichatservice.skills.dto.UserSkillCreateRequest;
import org.jim.aichatservice.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MarketplaceService {

    private static final int FEATURED_MAX = 10;

    private final MarketplaceItemRepository itemRepository;
    private final MarketplaceCategoryRepository categoryRepository;
    private final MarketplaceRatingRepository ratingRepository;
    private final MarketplaceInstallRepository installRepository;
    private final MarketplaceRegistryRepository registryRepository;
    private final McpServerConfigService mcpService;
    private final UserSkillService skillService;

    // ── Browse ────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public MarketplaceListResponse listItems(MarketplaceListRequest req) {
        Sort sort = resolveSort(req.sortBy());
        PageRequest pageRequest = PageRequest.of(req.page(), req.size(), sort);

        // Normalise empty strings to null so the JPQL :param IS NULL branch fires
        String itemType  = blankToNull(req.itemType());
        // Escape LIKE special characters before passing to the repository so that
        // user-supplied wildcards (%, _, \) are matched literally.  The JPQL query
        // uses ESCAPE '\\'  to honour these escapes.
        String keyword   = escapeLikePattern(blankToNull(req.keyword()));

        Page<MarketplaceItem> page = itemRepository.findByFilters(
                itemType, req.categoryId(), keyword, pageRequest);

        List<MarketplaceItemSummary> items = page.getContent()
                .stream()
                .map(this::toSummary)
                .toList();

        return new MarketplaceListResponse(items, page.getTotalElements(),
                page.getNumber(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public MarketplaceFeaturedResponse getFeatured(MarketplaceFeaturedRequest req) {
        String itemType = blankToNull(req.itemType());
        List<MarketplaceItem> items = itemRepository.findFeatured(
                itemType, PageRequest.of(0, FEATURED_MAX));
        return new MarketplaceFeaturedResponse(items.stream().map(this::toSummary).toList());
    }

    @Transactional(readOnly = true)
    public MarketplaceCategoriesResponse getCategories(MarketplaceCategoriesRequest req) {
        List<MarketplaceCategory> categories = (req.itemType() == null || req.itemType().isBlank())
                ? categoryRepository.findAllByOrderBySortOrderAscItemTypeAsc()
                : categoryRepository.findByItemTypeOrderBySortOrderAsc(req.itemType());

        List<MarketplaceCategoryResponse> result = categories.stream()
                .map(c -> new MarketplaceCategoryResponse(
                        c.getId(), c.getSlug(), c.getDisplayName(),
                        c.getDescription(), c.getIcon(), c.getItemType()))
                .toList();
        return new MarketplaceCategoriesResponse(result);
    }

    /**
     * Returns the full item detail, optionally enriched with user-specific state
     * (installed flag, user rating) when {@code callerUser} is non-null.
     */
    @Transactional(readOnly = true)
    public MarketplaceItemDetail getDetail(MarketplaceDetailRequest req, User callerUser) {
        MarketplaceItem item = itemRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Marketplace item not found"));

        Integer userRating = null;
        boolean installed  = false;

        if (callerUser != null) {
            userRating = ratingRepository.findByUserIdAndItemId(callerUser.getId(), item.getId())
                    .map(MarketplaceRating::getRating)
                    .orElse(null);
            installed = installRepository.existsByUserIdAndItemId(callerUser.getId(), item.getId());
        }

        return toDetail(item, userRating, installed);
    }

    @Transactional(readOnly = true)
    public MarketplaceRegistriesResponse getRegistries() {
        List<MarketplaceRegistryResponse> result = registryRepository.findAllByOrderBySortOrderAsc()
                .stream()
                .map(r -> new MarketplaceRegistryResponse(
                        r.getId(), r.getName(), r.getDescription(),
                        r.getUrl(), r.getIconUrl(), r.getRegistryType()))
                .toList();
        return new MarketplaceRegistriesResponse(result);
    }

    @Transactional(readOnly = true)
    public MarketplaceMyInstallsResponse getMyInstalls(User user) {
        List<String> itemIds = installRepository.findItemIdsByUserId(user.getId())
                .stream()
                .map(java.util.UUID::toString)
                .toList();
        return new MarketplaceMyInstallsResponse(itemIds);
    }

    // ── User actions ──────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public void install(User user, MarketplaceInstallRequest req) {
        MarketplaceItem item = itemRepository.findByIdAndStatus(req.itemId(), "active")
                .orElseThrow(() -> new BadRequestException("Marketplace item not found or unavailable"));

        if (installRepository.existsByUserIdAndItemId(user.getId(), item.getId())) {
            throw new BadRequestException("You have already installed this item");
        }

        // Delegate to the respective domain service — reuses its duplicate-name check
        try {
            if ("MCP".equals(item.getItemType())) {
                mcpService.create(user, new McpServerCreateRequest(
                        item.getName(), item.getServerUrl(), item.isRequiresAuth(), null));
            } else if ("SKILL".equals(item.getItemType())) {
                skillService.create(user, new UserSkillCreateRequest(
                        item.getName(), item.getShortDescription(), item.getSkillBody(),
                        null, null, null, null, null));
            }
        } catch (BadRequestException e) {
            // Name collision in user's existing config
            throw new BadRequestException(
                    "Cannot install: a " + item.getItemType() + " named '" + item.getName()
                    + "' already exists in your configuration. "
                    + "Please rename or remove it first.");
        }

        MarketplaceInstall install = MarketplaceInstall.builder().user(user).item(item).build();
        installRepository.save(install);
        itemRepository.incrementInstallCount(item.getId());

        log.info("Marketplace item installed, userId={} itemId={} type={} name={}",
                user.getId(), item.getId(), item.getItemType(), item.getName());
    }

    @Transactional(timeout = 30)
    public void uninstall(User user, MarketplaceUninstallRequest req) {
        MarketplaceItem item = itemRepository.findById(req.itemId())
                .orElseThrow(() -> new BadRequestException("Marketplace item not found"));

        if (!installRepository.existsByUserIdAndItemId(user.getId(), item.getId())) {
            throw new BadRequestException("Item is not installed");
        }

        // Use the atomic delete-and-count query to prevent a double-decrement race:
        // two concurrent uninstall requests can both pass the existsBy check above,
        // but only the one that actually deletes the row (returns 1) should decrement
        // the counter.  The second request's delete is a no-op (returns 0) and skips
        // the decrement, keeping the count accurate.
        int deleted = installRepository.deleteAndCountByUserIdAndItemId(user.getId(), item.getId());
        if (deleted > 0) {
            int updated = itemRepository.decrementInstallCount(item.getId());
            if (updated == 0) {
                log.warn("decrementInstallCount no-op — installCount was already 0, itemId={}", item.getId());
            }
        }

        // Remove the corresponding user_skills entry created during install.
        if ("SKILL".equals(item.getItemType())) {
            skillService.deleteByNameIfExists(user, item.getName());
        }

        log.info("Marketplace item uninstalled, userId={} itemId={}", user.getId(), item.getId());
    }

    @Transactional(timeout = 30)
    public void rate(User user, MarketplaceRateRequest req) {
        MarketplaceItem item = itemRepository.findById(req.itemId())
                .orElseThrow(() -> new BadRequestException("Marketplace item not found"));

        // Atomic upsert eliminates the read-modify-write race inherent in the
        // previous findByUserIdAndItemId → save → adjustCounters sequence.
        // Aggregates are recalculated from source data so ratingSum / ratingCount
        // are always accurate regardless of concurrent rating requests.
        ratingRepository.upsertRating(user.getId(), item.getId(), req.rating());
        itemRepository.recalculateRatingCounters(item.getId());

        log.info("Marketplace item rated, userId={} itemId={} rating={}",
                user.getId(), item.getId(), req.rating());
    }

    // ── Mapping helpers ───────────────────────────────────────────────────

    MarketplaceItemSummary toSummary(MarketplaceItem item) {
        return new MarketplaceItemSummary(
                item.getId(),
                item.getItemType(),
                item.getName(),
                item.getDisplayName(),
                item.getShortDescription(),
                item.getAuthor(),
                item.getIconName(),
                item.getInstallCount(),
                item.getAverageRating(),
                item.getRatingCount(),
                item.isFeatured(),
                parseTags(item.getTags()),
                item.getCategory() != null ? item.getCategory().getDisplayName() : null,
                item.getCreatedAt(),
                item.isBuiltin());
    }

    private MarketplaceItemDetail toDetail(MarketplaceItem item, Integer userRating, boolean installed) {
        return new MarketplaceItemDetail(
                item.getId(),
                item.getItemType(),
                item.getName(),
                item.getDisplayName(),
                item.getShortDescription(),
                item.getDescription(),
                item.getAuthor(),
                item.getIconName(),
                item.getServerUrl(),
                item.isRequiresAuth(),
                item.getSkillBody(),
                item.getInstallCount(),
                item.getAverageRating(),
                item.getRatingCount(),
                item.isFeatured(),
                parseTags(item.getTags()),
                item.getCategory() != null ? item.getCategory().getDisplayName() : null,
                item.getCreatedAt(),
                userRating,
                installed,
                item.isBuiltin());
    }

    private List<String> parseTags(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(t -> !t.isEmpty())
                .collect(Collectors.toList());
    }

    private Sort resolveSort(String sortBy) {
        return switch (sortBy == null ? "popular" : sortBy) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            case "rating" -> Sort.by(Sort.Direction.DESC, "ratingSum")
                    .and(Sort.by(Sort.Direction.DESC, "installCount"));
            default       -> Sort.by(Sort.Direction.DESC, "installCount");
        };
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    /**
     * Escape LIKE/ILIKE special characters so the keyword is matched literally.
     * Uses {@code !} as the ESCAPE character (matching the JPQL {@code ESCAPE '!'} clause)
     * to avoid backslash interpretation conflicts across Java text blocks, JPQL, and Hibernate HQL.
     * Characters escaped: {@code !} (escape char itself, must be first), {@code %}, {@code _}.
     * Returns {@code null} unchanged (preserves the "IS NULL" short-circuit in JPQL).
     */
    static String escapeLikePattern(String keyword) {
        if (keyword == null) return null;
        return keyword
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
