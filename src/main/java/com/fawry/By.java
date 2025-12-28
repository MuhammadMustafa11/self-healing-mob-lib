package com.fawry;

import com.fawry.utilities.Log;
import io.appium.java_client.AppiumDriver;
import org.openqa.selenium.*;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class By extends org.openqa.selenium.By {

    private static AppiumDriver driver;
    private final org.openqa.selenium.By originalBy;
    private final String variableName;
    private static final Map<String, org.openqa.selenium.By> healedCache = new ConcurrentHashMap<>();
    private static final ThreadLocal<String> currentVariableName = new ThreadLocal<>();
    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(10);

    private By(org.openqa.selenium.By by) {
        this.originalBy = by;
        this.variableName = currentVariableName.get();
        currentVariableName.remove(); // Clear after use
    }

    private By(org.openqa.selenium.By by, String variableName) {
        this.originalBy = by;
        this.variableName = variableName;
    }

    // Standard factory methods
    public static By xpath(String xpath) { return new By(org.openqa.selenium.By.xpath(xpath)); }
    public static By id(String id) { return new By(org.openqa.selenium.By.id(id)); }
    public static By name(String name) { return new By(org.openqa.selenium.By.name(name)); }
    public static By cssSelector(String selector) { return new By(org.openqa.selenium.By.cssSelector(selector)); }
    public static By className(String className) { return new By(org.openqa.selenium.By.className(className)); }
    public static By tagName(String tagName) { return new By(org.openqa.selenium.By.tagName(tagName)); }
    public static By linkText(String linkText) { return new By(org.openqa.selenium.By.linkText(linkText)); }
    public static By partialLinkText(String partialLinkText) { return new By(org.openqa.selenium.By.partialLinkText(partialLinkText)); }

    // Factory methods with variable name
    public static By xpath(String variableName, String xpath) { return new By(org.openqa.selenium.By.xpath(xpath), variableName); }
    public static By id(String variableName, String id) { return new By(org.openqa.selenium.By.id(id), variableName); }
    public static By name(String variableName, String name) { return new By(org.openqa.selenium.By.name(name), variableName); }
    public static By cssSelector(String variableName, String selector) { return new By(org.openqa.selenium.By.cssSelector(selector), variableName); }
    public static By className(String variableName, String className) { return new By(org.openqa.selenium.By.className(className), variableName); }
    public static By tagName(String variableName, String tagName) { return new By(org.openqa.selenium.By.tagName(tagName), variableName); }
    public static By linkText(String variableName, String linkText) { return new By(org.openqa.selenium.By.linkText(linkText), variableName); }
    public static By partialLinkText(String variableName, String partialLinkText) { return new By(org.openqa.selenium.By.partialLinkText(partialLinkText), variableName); }

    // Named locator builder
    public static NamedByBuilder named(String variableName) {
        return new NamedByBuilder(variableName);
    }

    // Set variable name for next locator creation
    public static void setVariableName(String variableName) {
        currentVariableName.set(variableName);
    }

    // Clear healed locators cache
    public static void clearHealedLocatorsCache() {
        LocatorCache.clearCache();
        healedCache.clear();
        Log.info("🗑️ Cleared all healed locators cache (in-memory and JSON)");
    }

    public static void setDriver(AppiumDriver appiumDriver) {
        driver = appiumDriver;
    }

    /**
     * Extract WebDriver from SearchContext for use in WebDriverWait
     */
    private WebDriver getWebDriverFromContext(SearchContext context) {
        // If context is already a WebDriver, use it directly
        if (context instanceof WebDriver) {
            return (WebDriver) context;
        }

        // If context is a WebElement, try to get the driver from it
        if (context instanceof WebElement) {
            try {
                // For Appium, we can try to get the driver through the element's parent
                // This is a fallback approach
            } catch (Exception e) {
                // Ignore
            }
        }

        // Fallback to static driver if available
        if (driver != null) {
            return driver;
        }

        // Last resort: try to get driver from the context's root
        // This works when context is a WebElement and we need its parent WebDriver
        throw new IllegalStateException("Cannot extract WebDriver from SearchContext. " +
                "Either pass a WebDriver as context or call By.setDriver() before using By locators.");
    }

    @Override
    public WebElement findElement(SearchContext context) {
        String locatorKey = this.originalBy.toString();
        if (!HealingContext.isHealingEnabled()) {
            return this.originalBy.findElement(context);
        }

        // Step 1: Check in-memory cache
        if (healedCache.containsKey(locatorKey)) {
            Log.info("✅ In-memory cache hit for: " + locatorKey);
            return healedCache.get(locatorKey).findElement(context);
        }

        // Step 2: Check JSON file cache
        org.openqa.selenium.By cachedBy = null;
        if (this.variableName != null && !this.variableName.isEmpty()) {
            cachedBy = LocatorCache.lookupByVariableName(this.variableName);
        }
        if (cachedBy == null) {
            cachedBy = LocatorCache.lookupByOriginalLocator(locatorKey);
        }
        if (cachedBy != null) {
            // Load into in-memory cache
            healedCache.put(locatorKey, cachedBy);
            Log.info("✅ JSON cache hit, loaded to memory: " + locatorKey);
            return cachedBy.findElement(context);
        }

        // Step 3: Try original locator
        try {
            WebDriver webDriver = getWebDriverFromContext(context);
            WebDriverWait wait = new WebDriverWait(webDriver, DEFAULT_WAIT);
            WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(this.originalBy));
            Log.info("✅ Original locator worked: " + locatorKey);
            return element;
        } catch (TimeoutException | InvalidElementStateException | NoSuchElementException e) {
            Log.info("⚠️ Element not found after wait for locator: " + locatorKey);
            Log.info("🔁 Attempting healing...");

            // Step 4: Trigger healing process
            org.openqa.selenium.By healedBy = this.healLocator(locatorKey, context);
            if (healedBy != null) {
                // Save to in-memory cache
                healedCache.put(locatorKey, healedBy);
                // Save to JSON cache
                LocatorCache.saveHealedLocator(this.variableName, locatorKey, healedBy);
                Log.info("✅ Healing successful. Cached healed locator: " + healedBy);

                WebDriver webDriver = getWebDriverFromContext(context);
                WebDriverWait wait = new WebDriverWait(webDriver, DEFAULT_WAIT);
                return wait.until(ExpectedConditions.presenceOfElementLocated(healedBy));
            }

            throw new NoSuchElementException("❌ Failed to heal locator: " + locatorKey, e);
        }
    }

    @Override
    public List<WebElement> findElements(SearchContext context) {
        String locatorKey = this.originalBy.toString();
        if (!HealingContext.isHealingEnabled()) {
            return this.originalBy.findElements(context);
        }

        // Step 1: Check in-memory cache
        if (healedCache.containsKey(locatorKey)) {
            Log.info("✅ In-memory cache hit for elements: " + locatorKey);
            return healedCache.get(locatorKey).findElements(context);
        }

        // Step 2: Check JSON file cache
        org.openqa.selenium.By cachedBy = null;
        if (this.variableName != null && !this.variableName.isEmpty()) {
            cachedBy = LocatorCache.lookupByVariableName(this.variableName);
        }
        if (cachedBy == null) {
            cachedBy = LocatorCache.lookupByOriginalLocator(locatorKey);
        }
        if (cachedBy != null) {
            // Load into in-memory cache
            healedCache.put(locatorKey, cachedBy);
            Log.info("✅ JSON cache hit for elements, loaded to memory: " + locatorKey);
            return cachedBy.findElements(context);
        }

        // Step 3: Try original locator
        try {
            WebDriver webDriver = getWebDriverFromContext(context);
            WebDriverWait wait = new WebDriverWait(webDriver, DEFAULT_WAIT);
            List<WebElement> elements = wait.until(ExpectedConditions.presenceOfAllElementsLocatedBy(this.originalBy));
            Log.info("✅ Original locator worked for elements: " + locatorKey);
            return elements;
        } catch (TimeoutException | InvalidElementStateException | NoSuchElementException e) {
            // For findElements, return empty list if timeout (don't throw exception)
            List<WebElement> elements = this.originalBy.findElements(context);
            if (elements.isEmpty()) {
                Log.info("⚠️ Elements not found after wait for locator: " + locatorKey);
                Log.info("🔁 Attempting healing...");

                // Step 4: Trigger healing process
                org.openqa.selenium.By healedBy = this.healLocator(locatorKey, context);
                if (healedBy != null) {
                    // Save to in-memory cache
                    healedCache.put(locatorKey, healedBy);
                    // Save to JSON cache
                    LocatorCache.saveHealedLocator(this.variableName, locatorKey, healedBy);
                    Log.info("✅ Healing successful for elements. Cached healed locator: " + healedBy);

                    WebDriver webDriver = getWebDriverFromContext(context);
                    WebDriverWait wait = new WebDriverWait(webDriver, DEFAULT_WAIT);
                    return wait.until(ExpectedConditions.presenceOfAllElementsLocatedBy(healedBy));
                }
            }
            return elements;
        }
    }

    /**
     * Heal locator using AIIntegrationService
     */
    private org.openqa.selenium.By healLocator(String rawLocator, SearchContext context) {
        try {
            // Get driver from context for healing
            AppiumDriver driverForHealing = null;

            if (context instanceof AppiumDriver) {
                driverForHealing = (AppiumDriver) context;
            } else if (context instanceof WebElement) {
                // Try to get driver from static field or throw error
                if (driver == null) {
                    Log.info("❌ AppiumDriver not set. Cannot capture XML for healing.");
                    return null;
                }
                driverForHealing = driver;
            } else {
                // Fallback to static driver
                if (driver == null) {
                    Log.info("❌ AppiumDriver not set. Cannot capture XML for healing.");
                    return null;
                }
                driverForHealing = driver;
            }

            Log.info("🤖 Healing locator: " + rawLocator);

            String cleanedLocator = rawLocator
                    .replace("By.xpath: ", "")
                    .replace("By.id: ", "")
                    .replace("By.name: ", "")
                    .replace("By.cssSelector: ", "")
                    .replace("By.className: ", "")
                    .replace("By.tagName: ", "")
                    .replace("By.linkText: ", "")
                    .replace("By.partialLinkText: ", "")
                    .trim();

            // Generate XML snapshot
            XmlGenerator xmlGenerator = new XmlGenerator();
            xmlGenerator.setDriver(driverForHealing);
            xmlGenerator.clearXmlSnapshotsDirectory();
            xmlGenerator.generatePageXML();

            // Call AI to analyze and fix locator
            String healedLocator = new AIIntegrationService().autoAnalyzeAndFix(cleanedLocator);
            if (healedLocator != null && !healedLocator.isEmpty()) {
                Log.info("🌐 AI returned healed locator: " + healedLocator);

                if (healedLocator.startsWith("By.id(")) {
                    String value = healedLocator.substring(7, healedLocator.length() - 2);
                    return org.openqa.selenium.By.id(value);
                } else if (healedLocator.startsWith("By.xpath(")) {
                    String value = healedLocator.substring(9, healedLocator.length() - 2);
                    return org.openqa.selenium.By.xpath(value);
                } else if (healedLocator.startsWith("By.name(")) {
                    String value = healedLocator.substring(8, healedLocator.length() - 2);
                    return org.openqa.selenium.By.name(value);
                } else if (healedLocator.startsWith("By.cssSelector(")) {
                    String value = healedLocator.substring(15, healedLocator.length() - 2);
                    return org.openqa.selenium.By.cssSelector(value);
                } else if (healedLocator.startsWith("By.className(")) {
                    String value = healedLocator.substring(13, healedLocator.length() - 2);
                    return org.openqa.selenium.By.className(value);
                } else if (healedLocator.startsWith("By.tagName(")) {
                    String value = healedLocator.substring(11, healedLocator.length() - 2);
                    return org.openqa.selenium.By.tagName(value);
                } else {
                    Log.info("⚠️ Unknown locator type, defaulting to XPath");
                    return org.openqa.selenium.By.xpath(healedLocator);
                }
            }
        } catch (Exception e) {
            Log.info("❌ Healing process failed for locator: " + rawLocator);
            e.printStackTrace();
        }

        return null;
    }

    @Override
    public String toString() {
        return "ByHealable(" + this.originalBy.toString() + ")";
    }

    /**
     * Builder class for creating named locators
     */
    public static class NamedByBuilder {
        private final String variableName;

        public NamedByBuilder(String variableName) {
            this.variableName = variableName;
        }

        public By xpath(String xpath) {
            return new By(org.openqa.selenium.By.xpath(xpath), variableName);
        }

        public By id(String id) {
            return new By(org.openqa.selenium.By.id(id), variableName);
        }

        public By name(String name) {
            return new By(org.openqa.selenium.By.name(name), variableName);
        }

        public By cssSelector(String selector) {
            return new By(org.openqa.selenium.By.cssSelector(selector), variableName);
        }

        public By className(String className) {
            return new By(org.openqa.selenium.By.className(className), variableName);
        }

        public By tagName(String tagName) {
            return new By(org.openqa.selenium.By.tagName(tagName), variableName);
        }

        public By linkText(String linkText) {
            return new By(org.openqa.selenium.By.linkText(linkText), variableName);
        }

        public By partialLinkText(String partialLinkText) {
            return new By(org.openqa.selenium.By.partialLinkText(partialLinkText), variableName);
        }
    }
}