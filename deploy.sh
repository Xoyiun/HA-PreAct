#!/bin/bash
set -e

COMPOSE_FILE="docker-compose.yml"

if [ ! -f "$COMPOSE_FILE" ]; then
    echo "❌ 找不到 $COMPOSE_FILE（請把 deploy.sh 與 docker-compose.yml 放在同一個資料夾）"
    exit 1
fi

# -----------------------
# 建立 Docker network（若不存在）
# -----------------------
if ! docker network ls | grep -q ha_net; then
    echo "建立 Docker network ha_net"
    docker network create ha_net
fi

# -----------------------
# 函式：選擇容器 or 外部接口
# -----------------------
choose_container() {
    local title="$1"
    local image_new="$2"

    echo "$title"
    echo "(-1) 使用外部接口（不使用 Docker container）"
    echo "(0) 建立新的容器（映像：$image_new）"

    local names=($(docker ps --format "{{.Names}}"))
    local count=${#names[@]}

    declare -A map
    map[-1]="__EXTERNAL__"
    map[0]="__NEW__"

    local i=1
    for name in "${names[@]}"; do
        echo "($i) $name"
        map[$i]=$name
        i=$((i+1))
    done

    while true; do
        read -p "請輸入編號: " choice
        if [[ "$choice" =~ ^-?[0-9]+$ && $choice -ge -1 && $choice -le $count ]]; then
            break
        fi
        echo "❌ 請輸入有效的編號（-1 ~ $count）"
    done

    selected=${map[$choice]}

    if [[ "$selected" == "__EXTERNAL__" ]]; then
        echo "使用外部接口，略過 Docker container 與 network 設定"
        selected="__EXTERNAL__"
        return
    fi

    if [[ "$selected" == "__NEW__" ]]; then
        read -p "輸入新容器名稱: " NAME
        echo "建立新容器：$NAME"
        docker run -d --name "$NAME" "$image_new"
        selected="$NAME"
    fi

    echo "選擇容器：$selected"
}

# -----------------------
# Home Assistant
# -----------------------
choose_container "搜尋 Home Assistant 連線目標..." "homeassistant/home-assistant:rc"
HA_TARGET="$selected"

if [[ "$HA_TARGET" != "__EXTERNAL__" ]]; then
    if ! docker network inspect ha_net | grep -q "\"Name\": \"$HA_TARGET\""; then
        docker network connect ha_net "$HA_TARGET"
    fi
fi

# -----------------------
# Ollama
# -----------------------
choose_container "搜尋 Ollama 連線目標..." "ollama/ollama:latest"
OLLAMA_TARGET="$selected"

if [[ "$OLLAMA_TARGET" != "__EXTERNAL__" ]]; then
    if ! docker network inspect ha_net | grep -q "\"Name\": \"$OLLAMA_TARGET\""; then
        docker network connect ha_net "$OLLAMA_TARGET"
    fi
fi

# -----------------------
# 啟動 Java Agent
# -----------------------
echo "啟動 Home Assistant Java Agent..."
docker compose -f docker-compose.yml up --build -d

read -p $'完成，請按任意按鍵進入容器命令行\n' -n 1 -s || true
docker exec -it ha_java_agent java -jar /app/app.jar