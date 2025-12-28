package com.ha.agent;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TimeZone;

public class Config {

    private static final Path CONFIG_PATH =
            Paths.get("data/config/agent.conf");

    private final Map<String, String> values = new LinkedHashMap<>();

    private Config() {}

    /* ---------- 載入 ---------- */
    public static Config load() {
        Config c = new Config();
        c.loadFromFile();
        return c;
    }

    private void loadFromFile() {
        values.clear();

        // 預設值
        values.put("AGENT_ENV", "default");
        values.put("AGENT_LOOP_INTERVAL", "30000");
        values.put("AGENT_TIMEZONE", "Asia/Taipei");
        values.put("HA_HOST", "http://home-assistant:8123");
        values.put("HA_LOG_PATH", "data/log");
        values.put("HA_STATES_PATH", "data/home-assistant_states");
        values.put("HA_TOKEN", "");
        values.put("OLLAMA_HOST", "http://ollama:11434");
        values.put("OLLAMA_MODEL", "llama3");
        values.put("OLLAMA_TIMEOUT", "600000");
        values.put("OLLAMA_USER_AGENT", "User didn't say any thing");

        if (!Files.exists(CONFIG_PATH)) {
            save();
            return;
        }

        try (BufferedReader br = Files.newBufferedReader(CONFIG_PATH)) {
            br.lines()
              .map(String::trim)
              .filter(l -> !l.isEmpty() && !l.startsWith("#"))
              .forEach(line -> {
                  int i = line.indexOf('=');
                  if (i > 0) {
                      values.put(
                          line.substring(0, i).trim(),
                          line.substring(i + 1).trim()
                      );
                  }
              });
        } catch (IOException e) {
            System.err.println("[CONFIG] 讀取失敗: " + e.getMessage());
        }
    }

    /* ---------- 存檔 ---------- */
    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (BufferedWriter bw = Files.newBufferedWriter(CONFIG_PATH)) {
                for (var e : values.entrySet()) {
                    bw.write(e.getKey() + "=" + e.getValue());
                    bw.newLine();
                }
            }
        } catch (IOException e) {
            System.err.println("[CONFIG] 寫入失敗: " + e.getMessage());
        }
    }

    /* ---------- CLI 操作 ---------- */
    public void set(String key, String value) {
        values.put(key, value);
        save();
    }

    public String get(String key) {
        return values.get(key);
    }

    public void dump() {
        values.forEach((k, v) -> {
            if (k.equals("HA_TOKEN")) {
                if (v != null && !v.isEmpty()) {
                    if (v.length() <= 6)
                        System.out.println(k + " = " + v.charAt(0) + "..." + v.charAt(v.length() - 1));
                    else
                        System.out.println(k + " = " + v.substring(0, 3) + "..." + v.substring(v.length() - 3));
                } else
                    System.out.println(k + " = ");
            } else
                System.out.println(k + " = " + v);
        });
    }

    /* ---------- HA Save 功能 ---------- */
    public void saveHaStates(String statesJson) {
        try {
            String statesDir = haStatesPath();
            Files.createDirectories(Paths.get(statesDir));

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss");
            String tz = agentTimezone();
            if (tz != null && !tz.isEmpty()) {
                sdf.setTimeZone(TimeZone.getTimeZone(tz));
            }

            String formattedTime = sdf.format(new Date());
            String statesFile = statesDir + "/" + formattedTime + ".json";

            Files.writeString(Paths.get(statesFile), statesJson);
            System.out.println("HA states saved to: " + statesFile);
        } catch (IOException e) {
            System.err.println("無法存放 HA 狀態: " + e.getMessage());
        }
    }

    /* ---------- Log Conversation 功能 ---------- */
    public void logConversation(String output) {
        try {
            String logDir = haLogPath();
            Files.createDirectories(Paths.get(logDir));

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss");
            String tz = agentTimezone();
            if (tz != null && !tz.isEmpty()) {
                sdf.setTimeZone(TimeZone.getTimeZone(tz));
            }
            String formattedTime = sdf.format(new Date());
            String logFile = logDir + "/" + formattedTime + ".log";

            SimpleDateFormat sdfTime = new SimpleDateFormat("HH:mm:ss");
            if (tz != null && !tz.isEmpty()) {
                sdfTime.setTimeZone(TimeZone.getTimeZone(tz));
            }
            String timeStr = sdfTime.format(new Date());

            String logEntry = String.format("[%s] OUTPUT_LEN=%d%nOUTPUT: %s%n%s%n",
                    timeStr, output.length(), output, "-".repeat(20));

            Files.writeString(Paths.get(logFile), logEntry, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("無法寫入對話紀錄: " + e.getMessage());
        }
    }

    /* ---------- 給 Client 用 ---------- */
    public String agentEnv() { return get("AGENT_ENV"); }
    public long agentLoopInterval() {
        try { return Long.parseLong(get("AGENT_LOOP_INTERVAL")); } catch (Exception e) { return 30000; }
    }
    public String haHost() { return get("HA_HOST"); }
    public String haToken() { return get("HA_TOKEN"); }
    public String haLogPath() { return get("HA_LOG_PATH"); }
    public String ollamaHost() { return get("OLLAMA_HOST"); }
    public String ollamaModel() { return get("OLLAMA_MODEL"); }
    public int ollamaTimeout() {
        try {
            return Integer.parseInt(get("OLLAMA_TIMEOUT"));
        } catch (Exception e) {
            return 600000;
        }
    }
    public String ollamaUserAgent() { return get("OLLAMA_USER_AGENT"); }
    public String agentTimezone() { return get("AGENT_TIMEZONE"); }
    public String haStatesPath() { return get("HA_STATES_PATH"); }
}
