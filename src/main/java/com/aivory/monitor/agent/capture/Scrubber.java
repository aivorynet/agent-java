package com.aivory.monitor.agent.capture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Removes secrets before data leaves the process.
 */
public final class Scrubber {

    public static final String HIDDEN = "[hidden]";

    private static final Pattern NAME = Pattern.compile(
            "pass(word|wd|phrase)?$|pwd|secret|token|api_?key|access_?key|private_?key|credential|authorization|cookie|session_?id|dsn$|connection_?string",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern[] TEXT = {
            // user:password@host in a URL
            Pattern.compile("(\\b[a-z][a-z0-9+.-]*://[^\\s:/@]*:)[^\\s@/]+(@)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(\\b(?:bearer|basic)\\s+)[A-Za-z0-9._~+/=-]{8,}()", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(\\b(?:password|passwd|pwd|secret|token|api_?key)[\"']?\\s*[=:]\\s*[\"']?)[^\\s\"'&,;}]+()", Pattern.CASE_INSENSITIVE),
            Pattern.compile("()\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*()"),
            Pattern.compile("()\\b(?:sk|pk|rk|ghp|gho|ghs|glpat|xox[abpr]|aiv_mon|AKIA)[-_]?[A-Za-z0-9_-]{12,}()"),
            Pattern.compile("()-----BEGIN [A-Z ]*PRIVATE KEY-----.*?(?:-----END [A-Z ]*PRIVATE KEY-----|$)()", Pattern.DOTALL),
    };

    private Scrubber() {
    }

    public static String text(String text) {
        for (Pattern pattern : TEXT) {
            text = pattern.matcher(text).replaceAll("$1" + java.util.regex.Matcher.quoteReplacement(HIDDEN) + "$2");
        }
        return text;
    }

    /** Works on the JSON tree of the report, so the objects of the program do not change. */
    public static JsonElement json(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return new JsonPrimitive(text(element.getAsString()));
        }
        if (element.isJsonArray()) {
            JsonArray out = new JsonArray();
            element.getAsJsonArray().forEach(item -> out.add(json(item)));
            return out;
        }
        if (!element.isJsonObject()) {
            return element;
        }
        JsonObject in = element.getAsJsonObject();
        JsonObject out = new JsonObject();
        // A captured variable: {"name": "password", "type": "...", "value": "..."}
        if (in.has("name") && in.has("value") && in.get("name").isJsonPrimitive() && NAME.matcher(in.get("name").getAsString()).find()) {
            out.add("name", in.get("name"));
            out.addProperty("type", in.has("type") ? in.get("type").getAsString() : "");
            out.addProperty("value", HIDDEN);
            return out;
        }
        for (Map.Entry<String, JsonElement> entry : in.entrySet()) {
            boolean secret = NAME.matcher(entry.getKey()).find() && !entry.getValue().isJsonNull();
            out.add(entry.getKey(), secret ? new JsonPrimitive(HIDDEN) : json(entry.getValue()));
        }
        return out;
    }
}
