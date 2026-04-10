package org.jim.aichatservice.marketplace;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.marketplace.dto.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class MarketplaceAdminService {

    private final MarketplaceItemRepository itemRepository;
    private final MarketplaceCategoryRepository categoryRepository;
    private final MarketplaceRegistryRepository registryRepository;

    // ── Items ─────────────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public MarketplaceItemSummary createItem(MarketplaceAdminItemRequest req) {
        if (itemRepository.existsByItemTypeAndName(req.itemType(), req.name())) {
            throw new BadRequestException(
                    "A marketplace item of type " + req.itemType()
                    + " named '" + req.name() + "' already exists");
        }

        MarketplaceCategory category = resolveCategory(req.categoryId());

        MarketplaceItem item = MarketplaceItem.builder()
                .itemType(req.itemType())
                .name(req.name())
                .displayName(req.displayName())
                .shortDescription(req.shortDescription())
                .description(req.description() != null ? req.description() : "")
                .category(category)
                .author(req.author() != null ? req.author() : "")
                .iconName(req.iconName() != null ? req.iconName() : "extension")
                .serverUrl(req.serverUrl())
                .requiresAuth(Boolean.TRUE.equals(req.requiresAuth()))
                .skillBody(req.skillBody() != null ? req.skillBody() : "")
                .tags(req.tags() != null ? req.tags() : "")
                .featured(Boolean.TRUE.equals(req.featured()))
                .status(StringUtils.hasText(req.status()) ? req.status() : "active")
                .build();

        item = itemRepository.save(item);
        log.info("Marketplace item created, id={} type={} name={}", item.getId(), item.getItemType(), item.getName());
        return toSummary(item);
    }

    @Transactional(timeout = 30)
    public MarketplaceItemSummary updateItem(MarketplaceAdminItemRequest req) {
        MarketplaceItem item = itemRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Marketplace item not found"));

        MarketplaceCategory category = resolveCategory(req.categoryId());

        item.setDisplayName(req.displayName());
        item.setShortDescription(req.shortDescription());
        if (req.description() != null) item.setDescription(req.description());
        item.setCategory(category);
        if (req.author() != null) item.setAuthor(req.author());
        if (req.iconName() != null) item.setIconName(req.iconName());
        if (req.serverUrl() != null) item.setServerUrl(req.serverUrl());
        if (req.requiresAuth() != null) item.setRequiresAuth(req.requiresAuth());
        if (req.skillBody() != null) item.setSkillBody(req.skillBody());
        if (req.tags() != null) item.setTags(req.tags());
        if (req.featured() != null) item.setFeatured(req.featured());
        if (StringUtils.hasText(req.status())) item.setStatus(req.status());
        item.setUpdatedAt(Instant.now());

        item = itemRepository.save(item);
        log.info("Marketplace item updated, id={}", item.getId());
        return toSummary(item);
    }

    @Transactional(timeout = 30)
    public void deleteItem(MarketplaceItemDeleteRequest req) {
        MarketplaceItem item = itemRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Marketplace item not found"));
        itemRepository.delete(item);
        log.info("Marketplace item deleted, id={}", req.id());
    }

    // ── Categories ────────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public MarketplaceCategoryResponse createCategory(MarketplaceAdminCategoryRequest req) {
        MarketplaceCategory category = MarketplaceCategory.builder()
                .itemType(req.itemType())
                .slug(req.slug())
                .displayName(req.displayName())
                .description(req.description())
                .icon(req.icon() != null ? req.icon() : "extension")
                .sortOrder(req.sortOrder() != null ? req.sortOrder() : 0)
                .build();
        category = categoryRepository.save(category);
        log.info("Marketplace category created, id={} slug={}", category.getId(), category.getSlug());
        return toCategoryResponse(category);
    }

    @Transactional(timeout = 30)
    public MarketplaceCategoryResponse updateCategory(MarketplaceAdminCategoryRequest req) {
        MarketplaceCategory category = categoryRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Category not found"));
        category.setDisplayName(req.displayName());
        if (req.description() != null) category.setDescription(req.description());
        if (req.icon() != null) category.setIcon(req.icon());
        if (req.sortOrder() != null) category.setSortOrder(req.sortOrder());
        category = categoryRepository.save(category);
        return toCategoryResponse(category);
    }

    @Transactional(timeout = 30)
    public void deleteCategory(MarketplaceCategoryDeleteRequest req) {
        MarketplaceCategory category = categoryRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Category not found"));
        categoryRepository.delete(category);
        log.info("Marketplace category deleted, id={}", req.id());
    }

    // ── Registries ────────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public MarketplaceRegistryResponse createRegistry(MarketplaceAdminRegistryRequest req) {
        MarketplaceRegistry registry = MarketplaceRegistry.builder()
                .name(req.name())
                .description(req.description())
                .url(req.url())
                .iconUrl(req.iconUrl())
                .registryType(req.registryType())
                .sortOrder(req.sortOrder() != null ? req.sortOrder() : 0)
                .build();
        registry = registryRepository.save(registry);
        log.info("Marketplace registry created, id={} name={}", registry.getId(), registry.getName());
        return toRegistryResponse(registry);
    }

    @Transactional(timeout = 30)
    public MarketplaceRegistryResponse updateRegistry(MarketplaceAdminRegistryRequest req) {
        MarketplaceRegistry registry = registryRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Registry not found"));
        registry.setName(req.name());
        if (req.description() != null) registry.setDescription(req.description());
        registry.setUrl(req.url());
        if (req.iconUrl() != null) registry.setIconUrl(req.iconUrl());
        registry.setRegistryType(req.registryType());
        if (req.sortOrder() != null) registry.setSortOrder(req.sortOrder());
        registry = registryRepository.save(registry);
        return toRegistryResponse(registry);
    }

    @Transactional(timeout = 30)
    public void deleteRegistry(MarketplaceRegistryDeleteRequest req) {
        MarketplaceRegistry registry = registryRepository.findById(req.id())
                .orElseThrow(() -> new BadRequestException("Registry not found"));
        registryRepository.delete(registry);
        log.info("Marketplace registry deleted, id={}", req.id());
    }

    // ── Mapping helpers ───────────────────────────────────────────────────

    private MarketplaceItemSummary toSummary(MarketplaceItem item) {
        // Reuse the mapper from MarketplaceService — but we can't easily reference it from here
        // without circular injection, so we inline the mapping.
        return new MarketplaceItemSummary(
                item.getId(), item.getItemType(), item.getName(), item.getDisplayName(),
                item.getShortDescription(), item.getAuthor(), item.getIconName(),
                item.getInstallCount(), item.getAverageRating(), item.getRatingCount(),
                item.isFeatured(), parseTags(item.getTags()),
                item.getCategory() != null ? item.getCategory().getDisplayName() : null,
                item.getCreatedAt(), item.isBuiltin());
    }

    private MarketplaceCategoryResponse toCategoryResponse(MarketplaceCategory c) {
        return new MarketplaceCategoryResponse(c.getId(), c.getSlug(),
                c.getDisplayName(), c.getDescription(), c.getIcon(), c.getItemType());
    }

    private MarketplaceRegistryResponse toRegistryResponse(MarketplaceRegistry r) {
        return new MarketplaceRegistryResponse(r.getId(), r.getName(),
                r.getDescription(), r.getUrl(), r.getIconUrl(), r.getRegistryType());
    }

    private MarketplaceCategory resolveCategory(java.util.UUID categoryId) {
        if (categoryId == null) return null;
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new BadRequestException("Category not found: " + categoryId));
    }

    private java.util.List<String> parseTags(String raw) {
        if (raw == null || raw.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(t -> !t.isEmpty())
                .collect(java.util.stream.Collectors.toList());
    }
}
