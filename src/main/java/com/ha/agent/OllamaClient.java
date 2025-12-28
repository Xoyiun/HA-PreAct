package com.ha.agent;

import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class OllamaClient {

    private final Config config;

    public OllamaClient(Config config) {
        this.config = config;
    }

    /* --------------------
     * Service Ping
     * -------------------- */
    public boolean ping() {
        try {
            URL url = new URL(config.ollamaHost() + "/api/tags");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestMethod("GET");
            boolean result = conn.getResponseCode() == 200;
            return result;
        } catch (Exception e) {
            return false;
        }
    }

    /* --------------------
     * Model Ping
     * 檢查指定模型是否存在
     * -------------------- */
    public boolean pingModel() {
        try {
            URL url = new URL(config.ollamaHost() + "/api/tags");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");

            if (conn.getResponseCode() != 200) {
                return false;
            }

            String response = readAll(conn.getInputStream());
            boolean result = response.contains("\"name\":\"" + config.ollamaModel() + "\"");
            return result;

        } catch (Exception e) {
            return false;
        }
    }

    /* --------------------
     * Chat（可直接丟 JSON，輸出 JSON）
     * POST /v1/chat/completions
     * -------------------- */
    public String chatJson(String jsonBody) {
        try {
            JSONObject json = new JSONObject(jsonBody);
            String model = json.optString("model", "");
            if ("".equals(model) || "OLLAMA_MODEL".equals(model)) {
                json.put("model", config.ollamaModel());
            }
            String modifiedJsonBody = json.toString();

            URL url = new URL(config.ollamaHost() + "/v1/chat/completions");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();

            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(config.ollamaTimeout());
            conn.setRequestProperty("Content-Type", "application/json");

            try (OutputStream os = conn.getOutputStream()) {
                os.write(modifiedJsonBody.getBytes(StandardCharsets.UTF_8));
            }

            if (conn.getResponseCode() != 200) {
                String error = "{\"error\": \"HTTP ERROR " + conn.getResponseCode() + "\"}";
                return error;
            }

            String result = readAll(conn.getInputStream());
            return result;

        } catch (Exception e) {
            String error = "{\"error\": \"" + escape(e.getMessage()) + "\"}";
            return error;
        }
    }

    /* --------------------
     * Utils
     * -------------------- */
    private static String readAll(InputStream is) throws IOException {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(is, StandardCharsets.UTF_8))) {

            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "");
    }
}
