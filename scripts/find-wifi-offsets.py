#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
#
# Finds the two byte offsets the no-multi-link Wi-Fi patch needs, for a new firmware's
# qca_cld3_wcn7750.ko. The shipped patch (features/wifi/.../patch-driver.sh and runtime.sh) is
# pinned to the exact ColorOS 16 driver (OPD2515_16.0.10.500); ColorOS 17 ships a different
# driver, so the offsets and both checksums must be recomputed from YOUR tablet's driver.
#
# The patch neutralises two guards so the driver connects without multi-link (MLO), which stops the
# link narrowing from 320 MHz to 80 MHz at light load:
#   - hdd_open_adapters_for_mission_mode: a conditional branch that skips 3 instructions (B.cond +12)
#   - wlan_vdev_set_dot11mode:            a CBNZ that skips 3 instructions   (CBNZ +12)
# Each is rewritten to an unconditional "B +12", taking the MLO-off path always.
#
# Pull the stock driver from the tablet (root), then run this on it:
#   adb pull /vendor_dlkm/lib/modules/qca_cld3_wcn7750.ko .
#   python3 scripts/find-wifi-offsets.py qca_cld3_wcn7750.ko
#
# Add --write patched.ko to also produce the patched file and its checksum. The script relies only
# on the standard library, so stock macOS/Linux python3 is enough.
#
# IMPORTANT: this is a best-effort locator. It flags the instructions that match the original
# patch's shape (a conditional skip of exactly 3 instructions inside each named function). On a new
# driver a function may contain more than one such branch, or the compiler may have changed the
# shape; when the script reports anything other than exactly one clean candidate per function, the
# driver must be disassembled and reviewed by hand before trusting any offset. A wrong offset can
# brick Wi-Fi, so never guess.

import argparse
import hashlib
import struct
import sys

FUNCS = ("hdd_open_adapters_for_mission_mode", "wlan_vdev_set_dot11mode")
B_PLUS_12 = 0x14000003  # unconditional "B +12", little-endian bytes 03 00 00 14


def die(msg):
    print(f"error: {msg}", file=sys.stderr)
    sys.exit(1)


def sx(value, bits):
    return value - (1 << bits) if value & (1 << (bits - 1)) else value


def le_hex(word):
    return bytes((word & 0xFF, (word >> 8) & 0xFF, (word >> 16) & 0xFF, (word >> 24) & 0xFF)).hex()


def classify(word):
    """Return (mnemonic, detail, byte_offset) for the branch families the patch touches, else None."""
    if (word & 0xFF000010) == 0x54000000:  # B.cond
        cond = ("eq", "ne", "cs", "cc", "mi", "pl", "vs", "vc",
                "hi", "ls", "ge", "lt", "gt", "le", "al", "nv")[word & 0xF]
        return (f"b.{cond}", None, sx((word >> 5) & 0x7FFFF, 19) * 4)
    if (word & 0x7E000000) == 0x34000000:  # CBZ / CBNZ
        reg = ("x" if (word >> 31) & 1 else "w") + str(word & 0x1F)
        return ("cbnz" if (word >> 24) & 1 else "cbz", reg, sx((word >> 5) & 0x7FFFF, 19) * 4)
    if (word & 0xFC000000) == 0x14000000:  # B
        return ("b", None, sx(word & 0x3FFFFFF, 26) * 4)
    return None


def parse_elf(data):
    """Minimal ELF64 little-endian reader. Returns (sections, symbols)."""
    if data[:4] != b"\x7fELF":
        die("not an ELF file")
    if data[4] != 2 or data[5] != 1:
        die("expected a 64-bit little-endian ELF (AArch64 kernel module)")
    e_machine = struct.unpack_from("<H", data, 18)[0]
    if e_machine != 183:
        die(f"not an AArch64 object (e_machine={e_machine}, expected 183)")
    e_shoff, = struct.unpack_from("<Q", data, 40)
    e_shentsize, e_shnum, e_shstrndx = struct.unpack_from("<HHH", data, 58)

    sections = []
    for i in range(e_shnum):
        base = e_shoff + i * e_shentsize
        name, s_type, flags, addr, offset, size, link, info, align, entsize = struct.unpack_from(
            "<IIQQQQIIQQ", data, base)
        sections.append(dict(name=name, type=s_type, addr=addr, offset=offset, size=size,
                             link=link, entsize=entsize))

    def cstr(blob, pos):
        end = blob.index(b"\x00", pos)
        return blob[pos:end].decode("utf-8", "replace")

    shstr = data[sections[e_shstrndx]["offset"]:
                 sections[e_shstrndx]["offset"] + sections[e_shstrndx]["size"]]
    for s in sections:
        s["sname"] = cstr(shstr, s["name"])

    symtab = next((s for s in sections if s["type"] == 2), None)  # SHT_SYMTAB
    if symtab is None:
        die("no symbol table (.symtab); the driver appears stripped and must be reviewed by hand")
    strtab = sections[symtab["link"]]
    strblob = data[strtab["offset"]:strtab["offset"] + strtab["size"]]

    symbols = {}
    count = symtab["size"] // symtab["entsize"]
    for i in range(count):
        st_name, st_info, st_other, st_shndx, st_value, st_size = struct.unpack_from(
            "<IBBHQQ", data, symtab["offset"] + i * symtab["entsize"])
        nm = cstr(strblob, st_name)
        if nm:
            symbols[nm] = dict(shndx=st_shndx, value=st_value, size=st_size)
    return sections, symbols


def func_file_offset(sections, sym):
    sec = sections[sym["shndx"]]
    # In a relocatable .ko, a symbol's st_value is its offset within its section.
    return sec["offset"] + sym["value"]


def find_candidates(data, file_off, size):
    found = []
    for pos in range(file_off, file_off + size, 4):
        word, = struct.unpack_from("<I", data, pos)
        info = classify(word)
        if not info:
            continue
        mnem, detail, branch_off = info
        # The patch targets a *conditional* skip of exactly 3 instructions (+12 bytes).
        if branch_off == 12 and mnem != "b":
            found.append((pos, word, mnem, detail))
    return found


def main():
    ap = argparse.ArgumentParser(description="Locate no-MLO Wi-Fi patch offsets in a driver .ko")
    ap.add_argument("driver", help="path to the stock qca_cld3_wcn7750.ko from the tablet")
    ap.add_argument("--write", metavar="OUT", help="also write the patched .ko here")
    args = ap.parse_args()

    try:
        data = bytearray(open(args.driver, "rb").read())
    except OSError as e:
        die(str(e))

    stock_sha = hashlib.sha256(data).hexdigest()
    sections, symbols = parse_elf(data)

    print(f"driver:     {args.driver}")
    print(f"STOCK_SHA:  {stock_sha}")
    print()

    patches = []
    clean = True
    for fn in FUNCS:
        sym = symbols.get(fn)
        print(f"== {fn} ==")
        if sym is None:
            print("  symbol not found — the driver may rename it; disassemble and review by hand.\n")
            clean = False
            continue
        if sym["size"] == 0:
            print("  symbol has zero size — cannot bound the function; review by hand.\n")
            clean = False
            continue
        file_off = func_file_offset(sections, sym)
        cands = find_candidates(data, file_off, sym["size"])
        if not cands:
            print("  no conditional +12 skip found — shape changed; review by hand.\n")
            clean = False
            continue
        for pos, word, mnem, detail in cands:
            tag = f"{mnem}" + (f" {detail}" if detail else "")
            print(f"  offset 0x{pos:x}  {le_hex(word)}  {tag} (skip +12)")
        if len(cands) != 1:
            print("  more than one candidate — do NOT guess; disassemble and pick the MLO guard.\n")
            clean = False
            continue
        pos, word, mnem, detail = cands[0]
        patches.append((pos, word))
        print()

    if not clean or len(patches) != len(FUNCS):
        print("Not every function produced exactly one clean candidate.")
        print("Disassemble the driver (e.g. llvm-objdump -d) and identify the MLO guard branch in")
        print("each function before editing patch-driver.sh. Nothing was written.")
        sys.exit(2)

    for pos, word in patches:
        struct.pack_into("<I", data, pos, B_PLUS_12)
    patched_sha = hashlib.sha256(data).hexdigest()

    print("All candidates clean. Paste into features/wifi/src/main/assets/oppopilot/wifi/:")
    print()
    print("  patch-driver.sh — replace STOCK_SHA / PATCHED_SHA and the two patch() lines:")
    print(f"    STOCK_SHA={stock_sha}")
    print(f"    PATCHED_SHA={patched_sha}")
    for pos, word in patches:
        print(f"    patch $(({hex(pos)})) {le_hex(word)}")
    print()
    print("  runtime.sh — replace STOCK_SHA / PATCHED_SHA with the same two values above.")
    print()
    print("  Also update the driver line in README.md / patch-driver.sh comment to this firmware,")
    print("  and re-run tests/test_wifi_recovery.py after editing.")

    if args.write:
        with open(args.write, "wb") as f:
            f.write(data)
        print(f"\npatched driver written: {args.write}  (sha256 {patched_sha})")


if __name__ == "__main__":
    main()
