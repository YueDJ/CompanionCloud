package xiaozhi.common.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;

class SensitiveDataUtilsTest {

    @Test
    void isSensitiveField_recognizes_known_field_names() {
        assertTrue(SensitiveDataUtils.isSensitiveField("api_key"));
        assertTrue(SensitiveDataUtils.isSensitiveField("API_KEY"));
        assertTrue(SensitiveDataUtils.isSensitiveField("personal_access_token"));
        assertTrue(SensitiveDataUtils.isSensitiveField("secret"));
        assertTrue(SensitiveDataUtils.isSensitiveField("secret_key"));
    }

    @Test
    void isSensitiveField_rejects_blank_and_unknown_field_names() {
        assertFalse(SensitiveDataUtils.isSensitiveField(""));
        assertFalse(SensitiveDataUtils.isSensitiveField("   "));
        assertFalse(SensitiveDataUtils.isSensitiveField(null));
        assertFalse(SensitiveDataUtils.isSensitiveField("not_a_secret"));
    }

    @Test
    void maskMiddle_returns_input_unchanged_for_short_or_blank_values() {
        assertNull(SensitiveDataUtils.maskMiddle(null));
        assertEquals("", SensitiveDataUtils.maskMiddle(""));
        assertEquals("a", SensitiveDataUtils.maskMiddle("a"));
    }

    @Test
    void maskMiddle_keeps_two_at_each_end_for_short_strings() {
        assertEquals("ab****yz", SensitiveDataUtils.maskMiddle("abcdefyz"));
    }

    @Test
    void maskMiddle_keeps_four_at_each_end_for_long_strings() {
        String masked = SensitiveDataUtils.maskMiddle("verylongapikeyvalue123");
        assertTrue(masked.startsWith("very"));
        assertTrue(masked.endsWith("e123"));
        assertTrue(masked.contains("****"));
        assertEquals("verylongapikeyvalue123".length(), masked.length());
    }

    @Test
    void isMaskedValue_detects_masked_values() {
        assertTrue(SensitiveDataUtils.isMaskedValue("ab****yz"));
        assertTrue(SensitiveDataUtils.isMaskedValue("abc****def****ghi"));
        assertFalse(SensitiveDataUtils.isMaskedValue("plainstring"));
    }

    @Test
    void isMaskedValue_rejects_blank_values() {
        assertFalse(SensitiveDataUtils.isMaskedValue(null));
        assertFalse(SensitiveDataUtils.isMaskedValue(""));
        assertFalse(SensitiveDataUtils.isMaskedValue("   "));
    }

    @Test
    void maskSensitiveFields_masks_known_sensitive_keys_only() {
        JSONObject source = new JSONObject();
        source.set("api_key", "sk-supersecretapikey");
        source.set("name", "alice");

        JSONObject masked = SensitiveDataUtils.maskSensitiveFields(source);

        String apiKey = (String) masked.get("api_key");
        assertTrue(apiKey.contains("****"));
        assertEquals("alice", masked.get("name"));
    }

    @Test
    void maskSensitiveFields_returns_null_when_input_is_null() {
        assertNull(SensitiveDataUtils.maskSensitiveFields(null));
    }

    @Test
    void allTwelveSensitiveKeysAreRecognized() {
        String[] keys = { "api_key", "personal_access_token", "access_token", "token", "secret",
                "access_key_secret", "secret_key", "secret_id", "api_secret", "authorization",
                "private_key", "app_secret" };
        for (String key : keys) {
            assertTrue(SensitiveDataUtils.isSensitiveField(key), key);
            assertTrue(SensitiveDataUtils.isSensitiveField(key.toUpperCase()), key);
        }
    }

    @Test
    void allMaskMarkersAreRecognized() {
        assertTrue(SensitiveDataUtils.isMaskedValue("***"));
        assertTrue(SensitiveDataUtils.isMaskedValue("****"));
        assertTrue(SensitiveDataUtils.isMaskedValue("******"));
        assertTrue(SensitiveDataUtils.isMaskedValue("你的密钥"));
        assertTrue(SensitiveDataUtils.isMaskedValue("••••••"));
    }

    @Test
    void mergeSensitiveFieldsRestoresMaskedValuesAndKeepsNewValues() {
        JSONObject original = new JSONObject();
        original.set("api_key", "real-key");
        original.set("name", "old");
        JSONObject updated = new JSONObject();
        updated.set("api_key", "ab****yz");
        updated.set("app_secret", "new-secret");
        updated.set("name", "new");

        JSONObject merged = SensitiveDataUtils.mergeSensitiveFields(original, updated);

        assertEquals("real-key", merged.get("api_key"));
        assertEquals("new-secret", merged.get("app_secret"));
        assertEquals("new", merged.get("name"));
    }

    @Test
    void mergeSensitiveFieldsRestoresNestedMaskedValues() {
        JSONObject original = new JSONObject();
        JSONObject originalNested = new JSONObject();
        originalNested.set("secret_id", "real-id");
        original.set("nested", originalNested);

        JSONObject updated = new JSONObject();
        JSONObject updatedNested = new JSONObject();
        updatedNested.set("secret_id", "******");
        updated.set("nested", updatedNested);

        JSONObject merged = SensitiveDataUtils.mergeSensitiveFields(original, updated);
        assertEquals("real-id", ((JSONObject) merged.get("nested")).get("secret_id"));
    }

    @Test
    void maskSensitiveFieldsHandlesJsonArrays() {
        JSONObject source = new JSONObject();
        JSONArray items = new JSONArray();
        JSONObject item = new JSONObject();
        item.set("api_secret", "verysecretvalue");
        items.add(item);
        source.set("items", items);

        JSONObject masked = SensitiveDataUtils.maskSensitiveFields(source);
        JSONArray maskedItems = (JSONArray) masked.get("items");
        String value = (String) ((JSONObject) maskedItems.get(0)).get("api_secret");
        assertTrue(value.contains("****"));
    }
}
