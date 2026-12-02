// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.wifi;

import java.security.MessageDigest;
import java.util.*;

/**
 * Finds the no-multi-link patch offsets in a {@code qca_cld3_wcn7750.ko} and produces the patched
 * bytes, entirely in-process. A Java port of {@code scripts/find-wifi-offsets.py}, so Ember can
 * patch any ColorOS 17 build's driver instead of only the one it shipped checksums for.
 *
 * <p>The patch neutralises two guards so the driver connects without MLO (which otherwise narrows
 * the link to 80 MHz at light load): in {@code hdd_open_adapters_for_mission_mode} and {@code
 * wlan_vdev_set_dot11mode}, a conditional branch that skips exactly three instructions becomes an
 * unconditional {@code B +12}. The analysis is deliberately strict: it patches only when each named
 * function has exactly one branch of that shape, the same rule the script enforces, since a wrong
 * offset can break Wi-Fi. No Android types, so it runs under plain JVM tests.
 */
public final class WifiDriverPatch {
  private WifiDriverPatch() {}

  static final String[] FUNCS = {"hdd_open_adapters_for_mission_mode", "wlan_vdev_set_dot11mode"};
  static final int B_PLUS_12 = 0x14000003; // unconditional "B +12", bytes 03 00 00 14

  /** The outcome of analysing a driver: either patchable with a definite result, or not. */
  public static final class Result {
    public final boolean patchable;
    public final String stockSha, patchedSha;
    /** File offsets that were rewritten, ascending. */
    public final int[] offsets;
    /** The four original bytes at each offset, file order, as hex (e.g. "61000054"), for readback. */
    public final String[] originalHex;
    /** The patched bytes, or null when not patchable. */
    public final byte[] patched;
    /** Why it isn't patchable, per function, for diagnostics; empty when it is. */
    public final List<String> notes;

    Result(boolean patchable, String stockSha, String patchedSha, int[] offsets, String[] originalHex, byte[] patched, List<String> notes) {
      this.patchable = patchable;
      this.stockSha = stockSha;
      this.patchedSha = patchedSha;
      this.offsets = offsets;
      this.originalHex = originalHex;
      this.patched = patched;
      this.notes = notes;
    }
  }

  public static Result analyze(byte[] driver) {
    List<String> notes = new ArrayList<>();
    String stockSha = sha256(driver);
    Elf elf;
    try {
      elf = new Elf(driver);
    } catch (IllegalArgumentException e) {
      notes.add(e.getMessage());
      return new Result(false, stockSha, null, null, null, null, notes);
    }
    int[] offsets = new int[FUNCS.length];
    String[] originalHex = new String[FUNCS.length];
    boolean ok = true;
    for (int i = 0; i < FUNCS.length; i++) {
      Elf.Sym sym = elf.symbols.get(FUNCS[i]);
      if (sym == null) {
        notes.add(FUNCS[i] + ": symbol not found (driver may rename it)");
        ok = false;
        continue;
      }
      if (sym.size == 0) {
        notes.add(FUNCS[i] + ": symbol has zero size");
        ok = false;
        continue;
      }
      List<Integer> cands = candidates(driver, elf.fileOffset(sym), (int) sym.size);
      if (cands.size() != 1) {
        notes.add(FUNCS[i] + ": " + (cands.isEmpty() ? "no" : cands.size()) + " conditional +12 skips found");
        ok = false;
        continue;
      }
      offsets[i] = cands.get(0);
      int w = word(driver, offsets[i]);
      originalHex[i] = String.format("%02x%02x%02x%02x", w & 0xFF, (w >> 8) & 0xFF, (w >> 16) & 0xFF, (w >> 24) & 0xFF);
    }
    if (!ok) return new Result(false, stockSha, null, null, null, null, notes);

    byte[] patched = driver.clone();
    for (int off : offsets) putWord(patched, off, B_PLUS_12);
    return new Result(true, stockSha, sha256(patched), offsets, originalHex, patched, notes);
  }

  /** File offsets within [start, start+size) of a conditional branch (B.cond/CBZ/CBNZ) skipping +12. */
  static List<Integer> candidates(byte[] data, int start, int size) {
    List<Integer> found = new ArrayList<>();
    for (int pos = start; pos + 4 <= start + size && pos + 4 <= data.length; pos += 4) {
      int word = word(data, pos);
      int branchOff;
      boolean conditional;
      if ((word & 0xFF000010) == 0x54000000) { // B.cond
        branchOff = signExtend((word >> 5) & 0x7FFFF, 19) * 4;
        conditional = true;
      } else if ((word & 0x7E000000) == 0x34000000) { // CBZ / CBNZ
        branchOff = signExtend((word >> 5) & 0x7FFFF, 19) * 4;
        conditional = true;
      } else {
        continue;
      }
      if (conditional && branchOff == 12) found.add(pos);
    }
    return found;
  }

  private static int signExtend(int value, int bits) {
    int signBit = 1 << (bits - 1);
    return (value & signBit) != 0 ? value - (1 << bits) : value;
  }

  private static int word(byte[] d, int pos) {
    return (d[pos] & 0xFF) | ((d[pos + 1] & 0xFF) << 8) | ((d[pos + 2] & 0xFF) << 16) | ((d[pos + 3] & 0xFF) << 24);
  }

  private static void putWord(byte[] d, int pos, int word) {
    d[pos] = (byte) word;
    d[pos + 1] = (byte) (word >> 8);
    d[pos + 2] = (byte) (word >> 16);
    d[pos + 3] = (byte) (word >> 24);
  }

  static String sha256(byte[] bytes) {
    try {
      StringBuilder s = new StringBuilder();
      for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) s.append(String.format("%02x", b & 0xFF));
      return s.toString();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Minimal AArch64 ELF64 little-endian reader: just the symbol table and section offsets. */
  static final class Elf {
    static final class Sym {
      final int shndx;
      final long value, size;

      Sym(int shndx, long value, long size) {
        this.shndx = shndx;
        this.value = value;
        this.size = size;
      }
    }

    final long[] secOffset;
    final Map<String, Sym> symbols = new HashMap<>();

    Elf(byte[] d) {
      if (d.length < 64 || d[0] != 0x7F || d[1] != 'E' || d[2] != 'L' || d[3] != 'F')
        throw new IllegalArgumentException("not an ELF file");
      if (d[4] != 2 || d[5] != 1) throw new IllegalArgumentException("not a 64-bit little-endian ELF");
      if (u16(d, 18) != 183) throw new IllegalArgumentException("not an AArch64 object");
      long shoff = u64(d, 40);
      int shentsize = u16(d, 58), shnum = u16(d, 60), shstrndx = u16(d, 62);

      long[] offset = new long[shnum], size = new long[shnum];
      int[] type = new int[shnum], link = new int[shnum];
      long[] entsize = new long[shnum];
      for (int i = 0; i < shnum; i++) {
        long base = shoff + (long) i * shentsize;
        type[i] = u32(d, base + 4);
        offset[i] = u64(d, base + 24);
        size[i] = u64(d, base + 32);
        link[i] = u32(d, base + 40);
        entsize[i] = u64(d, base + 56);
      }
      secOffset = offset;

      int symtab = -1;
      for (int i = 0; i < shnum; i++) if (type[i] == 2) symtab = i; // SHT_SYMTAB
      if (symtab < 0) throw new IllegalArgumentException("no symbol table (.symtab); driver is stripped");
      int strSec = link[symtab];
      long strBase = offset[strSec];
      long count = entsize[symtab] == 0 ? 0 : size[symtab] / entsize[symtab];
      for (long i = 0; i < count; i++) {
        long base = offset[symtab] + i * entsize[symtab];
        int stName = u32(d, base);
        int stShndx = u16(d, base + 6);
        long stValue = u64(d, base + 8), stSize = u64(d, base + 16);
        String nm = cstr(d, strBase + stName);
        if (!nm.isEmpty() && !symbols.containsKey(nm)) symbols.put(nm, new Sym(stShndx, stValue, stSize));
      }
    }

    /** In a relocatable .ko a symbol's value is its offset within its section. */
    int fileOffset(Sym sym) {
      return (int) (secOffset[sym.shndx] + sym.value);
    }

    private static int u16(byte[] d, long p) {
      int i = (int) p;
      return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8);
    }

    private static int u32(byte[] d, long p) {
      int i = (int) p;
      return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8) | ((d[i + 2] & 0xFF) << 16) | ((d[i + 3] & 0xFF) << 24);
    }

    private static long u64(byte[] d, long p) {
      return (u32(d, p) & 0xFFFFFFFFL) | ((u32(d, p + 4) & 0xFFFFFFFFL) << 32);
    }

    private static String cstr(byte[] d, long p) {
      int i = (int) p, end = i;
      while (end < d.length && d[end] != 0) end++;
      return new String(d, i, end - i, java.nio.charset.StandardCharsets.UTF_8);
    }
  }
}
