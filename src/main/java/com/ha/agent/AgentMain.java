package com.ha.agent;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Scanner;
import java.util.function.Consumer;

public class AgentMain {

    private static volatile boolean running = true;

    public static void main(String[] args) {
        Config config = Config.load();
        HaClient haClient = new HaClient(config);
        OllamaClient ollamaClient = new OllamaClient(config);

        /* --------------------
         * 啟動自檢
         * -------------------- */
        System.out.println("環境: " + config.agentEnv());
        System.out.println("HA 連線: " + (haClient.ping() ? "OK" : "FAIL"));
        System.out.println("Ollama 連線: " + (ollamaClient.ping() ? "OK" : "FAIL"));
        System.out.println("Ollama 模型: " + (ollamaClient.pingModel() ? "OK" : "NOT FOUND"));

        /* --------------------
         * 背景 Agent Loop
         * -------------------- */
        Thread agentLoop = new Thread(() -> {
            while (running) {
                try {
                    long nextInterval = config.agentLoopInterval();

                    // 1. 讀取 HA 資訊
                    String haData = haClient.fetchAllStates();
                    if (haData.startsWith("ERROR")) {
                        System.err.println("[Agent] HA 讀取失敗: " + haData);
                    } else {
                        // 2. 構建 Ollama 請求
                        String ollamaDefaultPrompt = "你是一個 Home Assistant 智慧家庭自動化 Agent。\n" +
                                "你的任務是根據目前的家庭設備狀態，判斷是否需要修改某些設備的狀態。\n" +
                                "請以 JSON 陣列格式回傳需要修改的實體列表，格式如下：\n" +
                                "[\n" +
                                "  {\n" +
                                "    \"entity_id\": \"目標實體ID\",\n" +
                                "    \"state\": \"新的狀態值\",\n" +
                                "    \"reason\": \"修改理由\"\n" +
                                "  }\n" +
                                "]\n" +
                                "如果不需要做任何修改，請回傳空陣列 []。\n" +
                                "請嚴格遵守 JSON 格式，不要輸出任何額外的文字說明。";
                        JSONObject payload = new JSONObject();
                        payload.put("model", config.ollamaModel());
                        payload.put("stream", false);
                        payload.put("format", "json");
                        JSONArray messages = new JSONArray();
                        messages.put(new JSONObject().put("role", "system").put("content", ollamaDefaultPrompt + "以下是用戶自定義提示詞：\n" + config.ollamaUserAgent()));
                        messages.put(new JSONObject().put("role", "user").put("content", "Current HA State: " + haData));
                        payload.put("messages", messages);

                        // 3. 丟入 Ollama
                        String responseJson = ollamaClient.chatJson(payload.toString());

                        // 4. 解析回應
                        String content = "";
                        try {
                            JSONObject resp = new JSONObject(responseJson);
                            if (resp.has("error")) {
                                System.err.println("[Agent] Ollama 錯誤: " + resp.get("error"));
                            } else if (resp.has("choices")) {
                                content = resp.getJSONArray("choices")
                                        .getJSONObject(0)
                                        .getJSONObject("message")
                                        .getString("content");
                            }
                        } catch (Exception e) {
                            System.err.println("[Agent] 解析 Ollama 回應失敗: " + e.getMessage());
                        }

                        if (!content.isEmpty()) {
                            try {
                                JSONArray actions = new JSONArray(content);
                                for (int i = 0; i < actions.length(); i++) {
                                    JSONObject action = actions.getJSONObject(i);
                                    if (action.has("entity_id") && action.has("state")) {
                                        String entityId = action.getString("entity_id");
                                        String newState = action.getString("state");
                                        String reason = action.optString("reason", "Agent update");

                                        JSONObject statePayload = new JSONObject();
                                        statePayload.put("state", newState);
                                        JSONObject attributes = new JSONObject();
                                        attributes.put("reason", reason);
                                        attributes.put("updated_by", "ha_java_agent");
                                        statePayload.put("attributes", attributes);

                                        haClient.setState(entityId, statePayload.toString());
                                        System.out.println("[Agent] 更新實體: " + entityId + " -> " + newState);
                                    }
                                }
                            } catch (Exception e) {
                                System.err.println("[Agent] 解析動作 JSON 失敗: " + e.getMessage());
                            }

                            // 6. 保存對話紀錄
                            config.logConversation(content);
                            System.out.println("[Agent] Loop 完成");
                        } else {
                            // Content is empty
                        }
                    }

                    Thread.sleep(nextInterval);
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    System.err.println("[Agent] Loop Error:");
                    e.printStackTrace();
                    try { Thread.sleep(5000); } catch (InterruptedException ex) {}
                }
            }
        });
        agentLoop.setDaemon(true);
        agentLoop.start();

        /* --------------------
         * 指令註冊表（字母排序）
         * -------------------- */
        Map<String, Consumer<String>> commands = new LinkedHashMap<>();

        // 幫助指令
        commands.put("help", msg -> {
            System.out.println("可用指令：");
            String fmt = "%-30s %s%n";
            System.out.printf(fmt, "config reload", "重新載入設定");
            System.out.printf(fmt, "config set [KEY] [VALUE]", "設定參數");
            System.out.printf(fmt, "config show", "顯示所有設定");
            System.out.printf(fmt, "ha device", "獲取 HA 所有設備狀態");
            System.out.printf(fmt, "ha ping", "測試 HA 連線");
            System.out.printf(fmt, "ha set [ID] [JSON]", "設定 HA 設備狀態");
            System.out.printf(fmt, "ollama chatJson [JSON]", "與 Ollama 聊天（JSON 格式）");
            System.out.printf(fmt, "ollama pingModel", "測試 Ollama 模型");
            System.out.printf(fmt, "ollama ping", "測試 Ollama 連線");
            System.out.printf(fmt, "help", "顯示此幫助訊息");
            System.out.printf(fmt, "exit", "退出程式");
        });

        // config
        commands.put("config reload", msg -> {
            System.out.println("重新載入設定...");
            config.load();
        });

        commands.put("config set", msg -> {
            String[] p = msg.split("\\s+", 2);
            if (p.length == 2) {
                config.set(p[0], p[1]);
                System.out.println("設定已更新");
            } else {
                System.out.println("用法: config set [KEY] [VALUE]");
            }
        });

        commands.put("config show", msg -> {
            config.dump();
        });

        // ha
        commands.put("ha device", msg -> {
            String result = haClient.fetchAllStates();
            System.out.println(result);
        });

        commands.put("ha ping", msg -> {
            boolean result = haClient.ping();
            System.out.println(result ? "OK" : "FAIL");
        });

        commands.put("ha set", msg -> {
            String[] parts = msg.split("\\s+", 2);
            if (parts.length == 2) {
                String result = haClient.setState(parts[0], parts[1]);
                System.out.println(result);
            } else {
                System.out.println("用法: ha set [EntityID] [JSON]");
            }
        });

        // ollama
        commands.put("ollama chatJson", msg -> {
            String body;

            if (!msg.isEmpty()) {
                // 單行模式
                body = msg;
            } else {
                // EOF 多行輸入模式
                System.out.println("請逐行輸入 JSON（Ctrl+D 結束，Windows: Ctrl+Z + Enter）：");

                StringBuilder sb = new StringBuilder();
                Scanner in = new Scanner(System.in);

                while (in.hasNextLine()) {
                    sb.append(in.nextLine()).append("\n");
                }

                body = sb.toString().trim();

                if (body.isEmpty()) {
                    System.out.println("未輸入任何內容，已取消");
                    return;
                }
            }

            String reply = ollamaClient.chatJson(body);
            System.out.println("[Ollama]");
            System.out.println(reply);
        });


        commands.put("ollama pingModel", msg -> {
            boolean result = ollamaClient.pingModel();
            String output = result ? "MODEL OK: " + config.ollamaModel() : "MODEL NOT FOUND: " + config.ollamaModel();
            System.out.println(output);
        });

        commands.put("ollama ping", msg -> {
            boolean result = ollamaClient.ping();
            String output = result ? "OK" : "FAIL";
            System.out.println(output);
        });

        // 退出指令
        commands.put("exit", msg -> {
            shutdown();
        });

        /* --------------------
         * CLI Loop
         * -------------------- */
        Scanner scanner = new Scanner(System.in);

        while (running) {
            System.out.print("agent> ");
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            boolean matched = false;

            //最長指令優先匹配
            for (String key : commands.keySet()) {
                if (input.equals(key) || input.startsWith(key + " ")) {
                    String remainder = input.length() > key.length() ? input.substring(key.length()).trim() : "";
                    commands.get(key).accept(remainder);
                    matched = true;
                    break;
                }
            }

            if (!matched)
                System.out.println("未知指令: " + input + "，請輸入 'help' 查看可用指令");
        }

        scanner.close();
        System.out.println("Agent 已停止");
    }

    private static void shutdown() {
        System.out.println("Agent shutting down...");
        running = false;
    }
}
