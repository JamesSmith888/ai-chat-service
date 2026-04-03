import re

with open('lib/features/settings/presentation/pages/settings_page.dart', 'r') as f:
    text = f.read()

# 1. Remove _AndroidAgentControlTile and _OverlayPermissionTile classes
text = re.sub(r'// ── Android Agent Control tile ──.*', '', text, flags=re.DOTALL)

# 2. Replace _buildCheckUpdateTile signature and UpdateIdle logic
old_build_check_update = '''  Widget _buildCheckUpdateTile(
    BuildContext context,
    UpdateState updateState,
    AppLocalizations l10n,
    ThemeData theme,
    ColorScheme colorScheme,
    WidgetRef ref,
  ) {'''

new_build_check_update = '''  Widget _buildCheckUpdateTile(
    BuildContext context,
    UpdateState updateState,
    AsyncValue<PackageInfo> currentVersionAsync,
    AppLocalizations l10n,
    ThemeData theme,
    ColorScheme colorScheme,
    WidgetRef ref,
  ) {'''

text = text.replace(old_build_check_update, new_build_check_update)

old_update_idle = '''      case UpdateIdle():
        trailing = const Icon(Icons.chevron_right_rounded);
        onTap = () => ref.read(updateProvider.notifier).checkForUpdate();'''

new_update_idle = '''      case UpdateIdle():
        subtitle = currentVersionAsync.when(
          data: (info) => 'v${info.version}',
          loading: () => null,
          error: (_, __) => null,
        );
        trailing = const Icon(Icons.chevron_right_rounded);
        onTap = () => ref.read(updateProvider.notifier).checkForUpdate();'''

text = text.replace(old_update_idle, new_update_idle)


# 3. In the UI tree, let's make replacements.
# Let's replace the rest carefully by using regex on the build method's ListView children

# We'll write the modified text back
with open('lib/features/settings/presentation/pages/settings_page.dart', 'w') as f:
    f.write(text)
