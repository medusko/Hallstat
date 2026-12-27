#!/usr/bin/env python3
"""
Configure Wi-Fi credentials (and optional Hallstat Proxy URL) on an ESP32-S3
86-Box Panel over USB Serial without exposing passwords in shell history.

Usage:
  python3 esp32/set_wifi.py --ssid "Your_2.4GHz_SSID" --prompt-password \
      --proxy "http://192.168.0.10:8675"
"""
import argparse
import getpass
import glob
import os
import shutil
import subprocess
import sys
import time


def detect_serial_port() -> str:
    candidates = sorted(
        glob.glob("/dev/cu.usbserial*")
        + glob.glob("/dev/cu.wchusbserial*")
        + glob.glob("/dev/ttyUSB*")
    )
    if not candidates:
        raise RuntimeError("No USB serial port found (/dev/cu.usbserial* or /dev/ttyUSB*).")
    return candidates[0]


def ensure_pyserial_python():
    try:
        import serial  # noqa: F401
        return
    except ImportError:
        pass
    esptool_bin = shutil.which("esptool") or shutil.which("esptool.py")
    if esptool_bin:
        with open(esptool_bin, "r", encoding="utf-8") as f:
            first = f.readline().strip()
        if first.startswith("#!"):
            py = first[2:].strip()
            if os.path.isfile(py) and py != sys.executable:
                os.execv(py, [py, __file__] + sys.argv[1:])
    raise RuntimeError("pyserial is not installed; run `pip install pyserial` or `brew install esptool`.")


def main():
    ensure_pyserial_python()
    import serial

    parser = argparse.ArgumentParser(description="Configure Hallstat ESP32-S3 86-Box Panel over USB Serial.")
    parser.add_argument("--port", default="", help="Serial port (auto-detected if omitted).")
    parser.add_argument("--ssid", required=True, help="2.4 GHz Wi-Fi network SSID.")
    parser.add_argument("--prompt-password", action="store_true", help="Prompt for Wi-Fi password with hidden input.")
    parser.add_argument("--proxy", default="", help="Optional Hallstat proxy URL (e.g. http://192.168.0.10:8675).")
    args = parser.parse_args()

    pw = os.environ.get("WIFI_PASSWORD", "")
    if args.prompt_password or not pw:
        pw = getpass.getpass(f"Wi-Fi password for '{args.ssid}': ")

    port = args.port or detect_serial_port()
    ser = serial.Serial()
    ser.port = port
    ser.baudrate = 115200
    ser.timeout = 0.3
    ser.dtr = False
    ser.rts = False
    ser.open()
    time.sleep(0.4)

    if args.proxy:
        ser.write(f"PROXY:{args.proxy.strip()}\n".encode("utf-8"))
        ser.flush()
        time.sleep(0.2)

    ser.write(f"WIFI:{args.ssid}|{pw}\n".encode("utf-8"))
    ser.flush()
    print(f"Sent Wi-Fi configuration for '{args.ssid}' to {port}. Waiting for panel confirmation...")

    end = time.time() + 20.0
    while time.time() < end:
        line = ser.readline().decode("utf-8", errors="replace").strip()
        if line:
            print(" ", line)
            if "[Weather]" in line:
                break
    ser.close()


if __name__ == "__main__":
    main()
