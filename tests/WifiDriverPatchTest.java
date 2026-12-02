package dev.mokomis.oppopilot.wifi;

import java.nio.*;
import java.util.*;

/**
 * WifiDriverPatch against a synthetic AArch64 relocatable ELF: it finds the one conditional +12
 * skip in each named function, reports the original bytes, rewrites them to B +12, and refuses
 * (changing nothing) when a function is missing, stripped, or has an ambiguous branch. The port's
 * agreement with the real driver's offsets and checksums is checked separately, on-device.
 */
public final class WifiDriverPatchTest {
  static void check(boolean v, String what) {
    if (!v) throw new AssertionError(what);
  }

  // Branch words, little-endian file bytes: b.ne +12 and cbnz w8,+12.
  static final int B_NE_12 = 0x54000061, CBNZ_W8_12 = 0x35000068, NOP = 0xD503201F;

  /** Builds an ELF with the two functions; each gets `words` as its .text body (4 bytes each). */
  static byte[] elf(Map<String, int[]> funcs, boolean withSymtab) {
    // Section layout: [0]=null [1]=.text [2]=.shstrtab [3]=.symtab [4]=.strtab
    List<String> names = new ArrayList<>(funcs.keySet());
    int textLen = 0;
    int[] funcOff = new int[names.size()];
    for (int i = 0; i < names.size(); i++) {
      funcOff[i] = textLen;
      textLen += funcs.get(names.get(i)).length * 4;
    }
    StringBuilder strtab = new StringBuilder("\0");
    int[] nameOff = new int[names.size()];
    for (int i = 0; i < names.size(); i++) {
      nameOff[i] = strtab.length();
      strtab.append(names.get(i)).append('\0');
    }
    byte[] strBytes = strtab.toString().getBytes();
    String shstr = "\0.text\0.shstrtab\0.symtab\0.strtab\0";
    byte[] shstrBytes = shstr.getBytes();

    int nsym = 1 + names.size();
    int symSize = nsym * 24;
    int ehdr = 64, shentsize = 64, shnum = 5;

    int textPos = ehdr;
    int shstrPos = textPos + textLen;
    int symPos = shstrPos + shstrBytes.length;
    int strPos = symPos + symSize;
    int shoff = strPos + strBytes.length;
    int total = shoff + shnum * shentsize;

    ByteBuffer b = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
    b.put(new byte[] {0x7f, 'E', 'L', 'F', 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0});
    b.putShort((short) 1); // e_type REL
    b.putShort((short) 183); // e_machine AArch64
    b.putInt(1); // e_version
    b.putLong(0).putLong(0); // e_entry, e_phoff
    b.putLong(shoff); // e_shoff
    b.putInt(0); // e_flags
    b.putShort((short) 64); // e_ehsize
    b.putShort((short) 0).putShort((short) 0); // phentsize, phnum
    b.putShort((short) shentsize);
    b.putShort((short) shnum);
    b.putShort((short) 2); // e_shstrndx -> .shstrtab

    b.position(textPos);
    for (String n : names) for (int w : funcs.get(n)) b.putInt(w);
    b.position(shstrPos);
    b.put(shstrBytes);
    b.position(symPos);
    b.putInt(0).put((byte) 0).put((byte) 0).putShort((short) 0).putLong(0).putLong(0); // null symbol
    for (int i = 0; i < names.size(); i++) {
      b.putInt(nameOff[i]);
      b.put((byte) 0x12).put((byte) 0); // STB_GLOBAL|STT_FUNC, other
      b.putShort((short) 1); // shndx -> .text
      b.putLong(funcOff[i]); // value = offset within .text
      b.putLong(funcs.get(names.get(i)).length * 4L); // size
    }
    b.position(strPos);
    b.put(strBytes);

    // Section headers
    b.position(shoff);
    putSh(b, 0, 0, 0, 0, 0, 0, 0); // null
    putSh(b, 1, 1, textPos, textLen, 0, 0, 0); // .text PROGBITS
    putSh(b, 7, 3, shstrPos, shstrBytes.length, 0, 0, 0); // .shstrtab STRTAB
    putSh(b, 17, withSymtab ? 2 : 1, symPos, symSize, 4, 0, 24); // .symtab (type 2) link->.strtab
    putSh(b, 25, 3, strPos, strBytes.length, 0, 0, 0); // .strtab STRTAB
    return b.array();
  }

  static void putSh(ByteBuffer b, int name, int type, long off, long size, int link, int info, long entsize) {
    b.putInt(name).putInt(type).putLong(0).putLong(0).putLong(off).putLong(size);
    b.putInt(link).putInt(info).putLong(1).putLong(entsize);
  }

  static LinkedHashMap<String, int[]> twoGoodFuncs() {
    LinkedHashMap<String, int[]> m = new LinkedHashMap<>();
    m.put("hdd_open_adapters_for_mission_mode", new int[] {NOP, B_NE_12, NOP, NOP});
    m.put("wlan_vdev_set_dot11mode", new int[] {NOP, NOP, CBNZ_W8_12, NOP});
    return m;
  }

  public static void main(String[] args) {
    WifiDriverPatch.Result r = WifiDriverPatch.analyze(elf(twoGoodFuncs(), true));
    check(r.patchable, "clean driver is patchable: " + r.notes);
    // func1 branch at text(64)+4; func2 at text + 16 + 8.
    check(r.offsets[0] == 64 + 4, "offset 0: " + r.offsets[0]);
    check(r.offsets[1] == 64 + 16 + 8, "offset 1: " + r.offsets[1]);
    check(r.originalHex[0].equals("61000054"), "orig0 " + r.originalHex[0]);
    check(r.originalHex[1].equals("68000035"), "orig1 " + r.originalHex[1]);
    for (int off : r.offsets)
      check(
          (r.patched[off] & 0xFF) == 0x03 && (r.patched[off + 1] & 0xFF) == 0x00
              && (r.patched[off + 2] & 0xFF) == 0x00 && (r.patched[off + 3] & 0xFF) == 0x14,
          "patched to B +12 at " + off);
    check(!r.stockSha.equals(r.patchedSha) && r.stockSha.length() == 64, "distinct hashes");

    // Stripped: no symbol table.
    check(!WifiDriverPatch.analyze(elf(twoGoodFuncs(), false)).patchable, "stripped refused");

    // A function with two +12 conditional skips is ambiguous: refuse.
    LinkedHashMap<String, int[]> ambiguous = twoGoodFuncs();
    ambiguous.put("hdd_open_adapters_for_mission_mode", new int[] {B_NE_12, B_NE_12, NOP, NOP});
    WifiDriverPatch.Result amb = WifiDriverPatch.analyze(elf(ambiguous, true));
    check(!amb.patchable && amb.patched == null, "ambiguous refused, nothing produced");

    // A missing guard branch: refuse.
    LinkedHashMap<String, int[]> noBranch = twoGoodFuncs();
    noBranch.put("wlan_vdev_set_dot11mode", new int[] {NOP, NOP, NOP, NOP});
    check(!WifiDriverPatch.analyze(elf(noBranch, true)).patchable, "no-branch refused");

    // Not an ELF at all.
    check(!WifiDriverPatch.analyze("not an elf".getBytes()).patchable, "non-ELF refused");
    System.out.println("PASS: Wi-Fi driver analyzer finds the two guards and refuses ambiguous or changed drivers");
  }
}
