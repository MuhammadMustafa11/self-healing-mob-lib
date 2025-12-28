package com.fawry;

import com.fawry.utilities.Log;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.openqa.selenium.By;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class LocatorCache {
    private static final String CACHE_DIR = "healed_locators";
    private static final String CACHE_FILE = "healed_locators_cache.json";
    private static final ObjectMapper mapper = new ObjectMapper();
    private static ObjectNode cacheData = null;
    private static boolean cacheLoaded = false;

    /**
     * Get the cache file path by finding project root (directory containing pom.xml)
     */
    private static Path getCacheFilePath() {
        Path currentPath = Paths.get("").toAbsolutePath();
        Path searchPath = currentPath;

        // Search for pom.xml in current directory and parent directories
        while (searchPath != null) {
            Path pomPath = searchPath.resolve("pom.xml");
            if (Files.exists(pomPath)) {
                return searchPath.resolve(CACHE_DIR).resolve(CACHE_FILE);
            }
            searchPath = searchPath.getParent();
        }

        // Fallback to current directory if pom.xml not found
        return currentPath.resolve(CACHE_DIR).resolve(CACHE_FILE);
    }

    /**
     * Ensure the cache directory exists
     */
    public static void ensureDirectoryExists() {
        try {
            Path cacheFilePath = getCacheFilePath();
            Path cacheDir = cacheFilePath.getParent();
            if (cacheDir != null) {
                Files.createDirectories(cacheDir);
                Log.info("✅ Cache directory ensured: " + cacheDir.toAbsolutePath());
            }
        } catch (IOException e) {
            Log.error("Failed to create cache directory", e);
        }
    }

    /**
     * Load cache from JSON file
     */
    private static void loadCache() {
        if (cacheLoaded) {
            return;
        }

        try {
            Path cacheFilePath = getCacheFilePath();
            File cacheFile = cacheFilePath.toFile();

            if (cacheFile.exists() && cacheFile.length() > 0) {
                cacheData = (ObjectNode) mapper.readTree(cacheFile);
                Log.info("✅ Loaded cache from: " + cacheFilePath.toAbsolutePath());
            } else {
                cacheData = mapper.createObjectNode();
                Log.info("📝 Created new cache file: " + cacheFilePath.toAbsolutePath());
            }
        } catch (IOException e) {
            Log.error("Failed to load cache file", e);
            cacheData = mapper.createObjectNode();
        }

        cacheLoaded = true;
    }

    /**
     * Save cache to JSON file
     */
    private static void saveCache() {
        try {
            ensureDirectoryExists();
            Path cacheFilePath = getCacheFilePath();
            mapper.writerWithDefaultPrettyPrinter().writeValue(cacheFilePath.toFile(), cacheData);
            Log.info("💾 Saved cache to: " + cacheFilePath.toAbsolutePath());
        } catch (IOException e) {
            Log.error("Failed to save cache file", e);
        }
    }

    /**
     * Generate a key from original locator string for lookup
     */
    private static String generateOriginalKey(String locatorString) {
        // Clean the locator string and create a safe key
        String key = locatorString
                .replace("By.xpath: ", "")
                .replace("By.id: ", "")
                .replace("By.name: ", "")
                .replace("By.cssSelector: ", "")
                .replace("By.className: ", "")
                .replace("By.tagName: ", "")
                .replace("By.linkText: ", "")
                .replace("By.partialLinkText: ", "")
                .replaceAll("[^a-zA-Z0-9_]", "_")
                .replaceAll("_{2,}", "_");
        return "original_" + key;
    }

    /**
     * Convert By object to string representation for storage
     */
    private static String byToString(org.openqa.selenium.By by) {
        return by.toString();
    }

    /**
     * Parse string representation back to By object
     */
    private static org.openqa.selenium.By stringToBy(String byString) {
        if (byString.startsWith("By.id(")) {
            String value = byString.substring(7, byString.length() - 2);
            return By.id(value);
        } else if (byString.startsWith("By.xpath(")) {
            String value = byString.substring(9, byString.length() - 2);
            return By.xpath(value);
        } else if (byString.startsWith("By.name(")) {
            String value = byString.substring(8, byString.length() - 2);
            return By.name(value);
        } else if (byString.startsWith("By.cssSelector(")) {
            String value = byString.substring(15, byString.length() - 2);
            return By.cssSelector(value);
        } else if (byString.startsWith("By.className(")) {
            String value = byString.substring(13, byString.length() - 2);
            return By.className(value);
        } else if (byString.startsWith("By.tagName(")) {
            String value = byString.substring(11, byString.length() - 2);
            return By.tagName(value);
        } else if (byString.startsWith("By.linkText(")) {
            String value = byString.substring(12, byString.length() - 2);
            return By.linkText(value);
        } else if (byString.startsWith("By.partialLinkText(")) {
            String value = byString.substring(19, byString.length() - 2);
            return By.partialLinkText(value);
        } else {
            Log.info("⚠️ Unknown locator format, defaulting to XPath: " + byString);
            return By.xpath(byString);
        }
    }

    /**
     * Lookup healed locator by variable name
     */
    public static org.openqa.selenium.By lookupByVariableName(String variableName) {
        loadCache();
        if (cacheData.has(variableName)) {
            String byString = cacheData.get(variableName).asText();
            Log.info("✅ Cache hit (variable name): " + variableName + " -> " + byString);
            return stringToBy(byString);
        }
        return null;
    }

    /**
     * Lookup healed locator by original locator string
     */
    public static org.openqa.selenium.By lookupByOriginalLocator(String originalLocator) {
        loadCache();
        String originalKey = generateOriginalKey(originalLocator);
        if (cacheData.has(originalKey)) {
            String byString = cacheData.get(originalKey).asText();
            Log.info("✅ Cache hit (original key): " + originalKey + " -> " + byString);
            return stringToBy(byString);
        }
        return null;
    }

    /**
     * Save healed locator with variable name and original locator key
     */
    public static void saveHealedLocator(String variableName, String originalLocator, org.openqa.selenium.By healedBy) {
        loadCache();
        String byString = byToString(healedBy);

        // Save by variable name (preferred)
        if (variableName != null && !variableName.isEmpty()) {
            cacheData.put(variableName, byString);
            Log.info("💾 Saved to cache (variable name): " + variableName + " -> " + byString);
        }

        // Also save by original locator key for lookup
        String originalKey = generateOriginalKey(originalLocator);
        cacheData.put(originalKey, byString);
        Log.info("💾 Saved to cache (original key): " + originalKey + " -> " + byString);

        saveCache();
    }

    /**
     * Save healed locator without variable name (only by original key)
     */
    public static void saveHealedLocator(String originalLocator, org.openqa.selenium.By healedBy) {
        saveHealedLocator(null, originalLocator, healedBy);
    }

    /**
     * Clear the cache file
     */
    public static void clearCache() {
        try {
            Path cacheFilePath = getCacheFilePath();
            File cacheFile = cacheFilePath.toFile();
            if (cacheFile.exists()) {
                cacheFile.delete();
                Log.info("🗑️ Cleared cache file: " + cacheFilePath.toAbsolutePath());
            }
            cacheData = mapper.createObjectNode();
            cacheLoaded = true;
        } catch (Exception e) {
            Log.error("Failed to clear cache file", e);
        }
    }
}

