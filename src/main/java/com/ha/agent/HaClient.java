package com.ha.agent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class HaClient {

    private final Config config;

    public HaClient(Config config) {
        this.config = config;
    }

    /* --------------------
     * 基本連線測試（包含 Token 驗證）
     * -------------------- */
    public boolean ping() {
        try {
            URL url = new URL(config.haHost() + "/api/");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestProperty("Authorization", "Bearer " + config.haToken());
            conn.setRequestMethod("GET");

            int code = conn.getResponseCode();
            boolean result = code == 200;
            return result;
        } catch (Exception e) {
            return false;
        }
    }

    /* --------------------
     * 取得所有 Entity 狀態（原始 JSON）
     * -------------------- */
    public String fetchAllStates() {
        try {
            URL url = new URL(config.haHost() + "/api/states");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Authorization", "Bearer " + config.haToken());
            conn.setRequestMethod("GET");

            if (conn.getResponseCode() != 200) {
                String error = "ERROR: HTTP " + conn.getResponseCode();
                return error;
            }

            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(conn.getInputStream()));

            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            String result = sb.toString();
            config.saveHaStates(result);
            return result;

        } catch (Exception e) {
            String error = "ERROR: " + e.getMessage();
            return error;
        }
    }

    /* --------------------
     * 取得單一 Entity 狀態
     * -------------------- */
    public String fetchEntity(String entityId) {
        try {
            URL url = new URL(config.haHost() + "/api/states/" + entityId);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Authorization", "Bearer " + config.haToken());
            conn.setRequestMethod("GET");

            if (conn.getResponseCode() != 200) {
                String error = "ERROR: HTTP " + conn.getResponseCode();
                return error;
            }

            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(conn.getInputStream()));

            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            String result = sb.toString();
            return result;

        } catch (Exception e) {
            String error = "ERROR: " + e.getMessage();
            return error;
        }
    }

    /* --------------------
     * 設定單一 Entity 狀態
     * -------------------- */
    public String setState(String entityId, String stateJson) {
        try {
            URL url = new URL(config.haHost() + "/api/states/" + entityId);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Authorization", "Bearer " + config.haToken());
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = stateJson.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            if (conn.getResponseCode() != 200 && conn.getResponseCode() != 201) {
                String error = "ERROR: HTTP " + conn.getResponseCode();
                return error;
            }

            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(conn.getInputStream()));

            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            String result = sb.toString();
            return result;

        } catch (Exception e) {
            String error = "ERROR: " + e.getMessage();
            return error;
        }
    }
}
