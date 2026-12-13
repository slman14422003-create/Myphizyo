import os
import struct
import sys
import zipfile

PAGE = 0x4000
PT_LOAD = 1
PT_GNU_RELRO = 0x6474E552


def inspect(data):
    if data[:4] != b"\x7fELF" or data[4] != 2:
        return None
    phoff = struct.unpack_from("<Q", data, 0x20)[0]
    phentsize, phnum = struct.unpack_from("<HH", data, 0x36)
    problems = []
    for i in range(phnum):
        off = phoff + i * phentsize
        p_type, _, _, vaddr, _, _, memsz, align = struct.unpack_from("<IIQQQQQQ", data, off)
        if p_type == PT_LOAD and align < PAGE:
            problems.append("LOAD align 0x%x" % align)
        if p_type == PT_GNU_RELRO and (vaddr + memsz) % PAGE != 0:
            problems.append("RELRO end 0x%x not 16KB aligned" % (vaddr + memsz))
    return problems


def main(paths):
    lines = ["| APK | library | result |", "|---|---|---|"]
    failed = 0
    for apk in paths:
        with zipfile.ZipFile(apk) as z:
            for name in sorted(z.namelist()):
                if not name.endswith(".so"):
                    continue
                abi = name.split("/")[1] if name.startswith("lib/") else ""
                if abi not in ("arm64-v8a", "x86_64"):
                    continue
                problems = inspect(z.read(name))
                if problems is None:
                    continue
                if problems:
                    failed += 1
                    lines.append("| %s | %s | FAIL: %s |" % (os.path.basename(apk), name, "; ".join(problems)))
    if failed == 0:
        lines.append("| all | all 64-bit libraries | OK |")
    report = "\n".join(lines)
    print(report)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("\n## 16 KB native alignment\n" + report + "\n")
    if failed and "--strict" in sys.argv:
        sys.exit(1)


if __name__ == "__main__":
    main([a for a in sys.argv[1:] if not a.startswith("--")])
