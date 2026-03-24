-- V14: Add is_builtin flag to marketplace_items.
--
-- Built-in skills are bundled with ai-chat-agent and are active for ALL users
-- without installation.  Showing them as "uninstalled" in the marketplace is
-- misleading; the client should display an "内置" badge instead of an Install
-- button when this flag is true.

ALTER TABLE marketplace_items ADD COLUMN IF NOT EXISTS is_builtin BOOLEAN NOT NULL DEFAULT FALSE;

-- Mark the five built-in client-tool skills as builtin.
UPDATE marketplace_items SET is_builtin = TRUE
WHERE item_type = 'SKILL'
  AND name IN ('amap-navigation', 'phone-call', 'sms', 'web-browser', 'app-launcher');
