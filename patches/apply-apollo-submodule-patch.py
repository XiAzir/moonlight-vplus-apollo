#!/usr/bin/env python3
"""Idempotently injects Apollo LiSendExecServerCmd into moonlight-common-c submodule."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parent.parent
COMMON_C = ROOT / "app" / "src" / "main" / "jni" / "moonlight-core" / "moonlight-common-c" / "src"


def patch_file(path: Path, marker: str, anchor: str, replacement: str) -> None:
    text = path.read_text(encoding="utf-8")
    if marker in text:
        print(f"[skip] {path.name} already contains {marker}")
        return
    if anchor not in text:
        raise RuntimeError(f"Anchor not found in {path}: {anchor!r}")
    path.write_text(text.replace(anchor, replacement, 1), encoding="utf-8", newline="\n")
    print(f"[patched] {path.name}")


def main() -> int:
    if not COMMON_C.is_dir():
        raise RuntimeError(f"moonlight-common-c submodule missing at {COMMON_C}")

    patch_file(
        COMMON_C / "Limelight.h",
        marker="LiSendExecServerCmd",
        anchor="#ifdef __cplusplus\n}\n#endif",
        replacement=(
            "// Apollo protocol extension: execute 0-based server command over control channel.\n"
            "int LiSendExecServerCmd(uint8_t cmdId);\n\n"
            "#ifdef __cplusplus\n}\n#endif"
        ),
    )

    patch_file(
        COMMON_C / "Limelight-internal.h",
        marker="CTRL_CHANNEL_SERVERCTL",
        anchor="#define CTRL_CHANNEL_TOUCH        0x05",
        replacement=(
            "#define CTRL_CHANNEL_TOUCH        0x05\n"
            "#define CTRL_CHANNEL_SERVERCTL    0x08"
        ),
    )

    ctrl = COMMON_C / "ControlStream.c"
    text = ctrl.read_text(encoding="utf-8")
    if "LiSendExecServerCmd" in text:
        print(f"[skip] {ctrl.name} already contains LiSendExecServerCmd")
    else:
        impl = (
            "\n// Apollo protocol extension: execute host server command (packet type 0x3000).\n"
            "int LiSendExecServerCmd(uint8_t cmdId) {\n"
            "    uint8_t payload[4] = {cmdId, 0, 0, 0};\n"
            "    if (AppVersionQuad[0] < 7 || packetTypes == NULL) {\n"
            "        return -2;\n"
            "    }\n"
            "    return sendMessageAndForget(\n"
            "        0x3000,\n"
            "        sizeof(payload),\n"
            "        payload,\n"
            "        CTRL_CHANNEL_SERVERCTL,\n"
            "        ENET_PACKET_FLAG_RELIABLE,\n"
            "        false\n"
            "    ) ? 0 : -4;\n"
            "}\n"
        )
        ctrl.write_text(text + impl, encoding="utf-8", newline="\n")
        print(f"[patched] {ctrl.name}")

    return 0


if __name__ == "__main__":
    sys.exit(main())
