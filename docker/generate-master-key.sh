#!/usr/bin/env bash
# 生成凭证加密主密钥，输出 32 字节随机值的 Base64 编码。
# 用法：./generate-master-key.sh   （或：bash generate-master-key.sh）
# 将输出的值填入 docker/.env 的 DATA_AGENT_MASTER_KEY，或部署环境变量。
# 注意：生成后请妥善备份；丢失或更换主密钥会导致历史密文无法解密。
set -euo pipefail

if command -v openssl >/dev/null 2>&1; then
    key="$(openssl rand -base64 32 | tr -d '\n')"
else
    key="$(head -c 32 /dev/urandom | base64 | tr -d '\n')"
fi

echo "DATA_AGENT_MASTER_KEY=$key"
