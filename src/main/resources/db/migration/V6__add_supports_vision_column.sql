-- V6: Add supports_vision flag to user_api_configs
-- Indicates whether the saved model supports multimodal (image/document/audio/video) input.
-- Derived client-side from the selected ModelInfo.supportsVision returned by the Python model-list API.
-- Defaults to TRUE so existing configs continue to show the attachment button;
-- the Python chat_node will strip attachments and emit a warning if the model
-- actually rejects them at runtime.
ALTER TABLE user_api_configs
    ADD COLUMN supports_vision BOOLEAN NOT NULL DEFAULT TRUE;
