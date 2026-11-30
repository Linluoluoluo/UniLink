#!/usr/bin/env python3
"""给课堂演示账号（林夏 / 陈屿 / 周宁）设置登录密码，供远程环境用「账号密码登录」。

远程服务器的验证码走真实 SMTP，演示账号的 @unilink.local 邮箱收不到，所以演示时改用密码登录。
密码由运行脚本的人在提示处输入（不回显），脚本按 PasswordUtil 的格式生成哈希：
pbkdf2$120000$<16 字节盐 hex>$<PBKDF2WithHmacSHA256 32 字节 hex>，每个账号用不同的盐。

用法（在服务器上）：python3 set-demo-password.py
默认通过 docker 容器 unilink-mysql 写入 unilink_leo 库，可用环境变量 MYSQL_CONTAINER / MYSQL_DATABASE 覆盖。
"""
import getpass
import hashlib
import os
import secrets
import subprocess
import sys

ACCOUNTS = [
    "demo.buddy.01@unilink.local",
    "demo.buddy.02@unilink.local",
    "demo.buddy.03@unilink.local",
]
ITERATIONS = 120_000


def encode(password: str) -> str:
    salt = secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, ITERATIONS, 32)
    return f"pbkdf2${ITERATIONS}${salt.hex()}${digest.hex()}"


def main() -> int:
    password = getpass.getpass("演示账号密码（至少 8 位）：")
    if len(password) < 8:
        print("密码至少 8 位", file=sys.stderr)
        return 1
    if getpass.getpass("再输入一次：") != password:
        print("两次输入不一致", file=sys.stderr)
        return 1
    statements = ["SET NAMES utf8mb4;"]
    for email in ACCOUNTS:
        statements.append(
            f"UPDATE unilink_user SET password_hash='{encode(password)}', updated_at=NOW() WHERE email='{email}';"
        )
    statements.append(
        "SELECT nickname, email, password_hash LIKE 'pbkdf2$%' AS has_password FROM unilink_user "
        "WHERE email IN (" + ",".join(f"'{email}'" for email in ACCOUNTS) + ");"
    )
    container = os.environ.get("MYSQL_CONTAINER", "unilink-mysql")
    database = os.environ.get("MYSQL_DATABASE", "unilink_leo")
    command = [
        "docker", "exec", "-i", container, "sh", "-c",
        f'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 {database}',
    ]
    result = subprocess.run(command, input="\n".join(statements), text=True, capture_output=True)
    print(result.stdout)
    errors = "\n".join(line for line in result.stderr.splitlines() if "Using a password" not in line)
    if errors:
        print(errors, file=sys.stderr)
    return result.returncode


if __name__ == "__main__":
    sys.exit(main())
