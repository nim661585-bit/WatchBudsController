#!/usr/bin/env python3
"""上传 APK 到蓝奏云，并把分享链接与提取码写入 GitHub Actions 环境。"""

import os
import shutil
import sys
import tempfile
from pathlib import Path

from lanzou.api import LanZouCloud


def main() -> int:
    if len(sys.argv) != 4:
        print("用法: upload_lanzou.py <apk_path> <file_name> <folder_id>", file=sys.stderr)
        return 2

    apk_path = Path(sys.argv[1]).resolve()
    file_name = sys.argv[2]
    folder_id = int(sys.argv[3])
    phpdisk_info = os.environ.get("LANZOU_PHPDISK_INFO", "").strip()
    ylogin = os.environ.get("LANZOU_YLOGIN", "").strip()

    if not apk_path.is_file():
        print(f"文件不存在: {apk_path}", file=sys.stderr)
        return 2
    if not phpdisk_info:
        print("缺少 LANZOU_PHPDISK_INFO", file=sys.stderr)
        return 2

    client = LanZouCloud()
    cookies = {"phpdisk_info": phpdisk_info}
    if ylogin:
        cookies["ylogin"] = ylogin
    if client.login_by_cookie(cookies) != LanZouCloud.SUCCESS:
        print("蓝奏云登录失败，请更新 LANZOU_PHPDISK_INFO", file=sys.stderr)
        return 1

    client.ignore_limits()
    with tempfile.TemporaryDirectory(prefix="watchbuds-lanzou-") as temp_dir:
        upload_path = Path(temp_dir) / file_name
        shutil.copy2(apk_path, upload_path)
        result = client.upload_file(str(upload_path), folder_id=folder_id)
    if result != LanZouCloud.SUCCESS:
        print(f"蓝奏云上传失败，返回码: {result}", file=sys.stderr)
        return 1

    uploaded = [item for item in client.get_file_list(folder_id) if item.name == file_name]
    if not uploaded:
        print("上传完成但未找到目标文件", file=sys.stderr)
        return 1

    share = client.get_share_info(folder_id, is_file=False)
    if share.code != LanZouCloud.SUCCESS or not share.url:
        print(f"获取蓝奏云文件夹分享链接失败，返回码: {share.code}", file=sys.stderr)
        return 1

    github_env = os.environ.get("GITHUB_ENV")
    if not github_env:
        print(f"分享链接: {share.url}", file=sys.stderr)
        print(f"提取码: {share.pwd}", file=sys.stderr)
        return 0

    with open(github_env, "a", encoding="utf-8") as output:
        output.write(f"LANZOU_SHARE_URL={share.url}\n")
        output.write(f"LANZOU_EXTRACT_CODE={share.pwd}\n")
    print(f"蓝奏云上传成功: {file_name}")
    print(f"分享链接: {share.url}")
    print(f"提取码: {share.pwd or '无'}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
