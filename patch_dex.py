#!/usr/bin/env python3
"""
Replace classes.dex in a seed APK with a new one.
Usage: python3 patch_dex.py <seed_apk> <new_dex> <output_apk>
This guarantees Android-compatible ZIP structure.
"""
import zipfile, os, sys

def main():
    if len(sys.argv) != 4:
        print(f"Usage: {sys.argv[0]} <seed.apk> <new_dex> <output.apk>")
        sys.exit(1)

    seed = sys.argv[1]
    new_dex = sys.argv[2]
    out_apk = sys.argv[3]

    # Read all data from seed first (before closing)
    seed_data = {}
    seed_infos = []
    with zipfile.ZipFile(seed, 'r') as z:
        for info in z.infolist():
            seed_data[info.filename] = z.read(info.filename)
            seed_infos.append((info.filename, info.compress_type, info.file_size))

    # Write output APK — удаляем старые META-INF, apksigner создаст новые
    SKIP_META = {'META-INF/', 'META-INF/androidx.annotation_annotation_experimental/'}
    clean_infos = []
    for name, ctype, orig_size in seed_infos:
        if any(name.startswith(p) or name == p for p in SKIP_META):
            print(f"  🗑 Removed: {name}")
            continue
        clean_infos.append((name, ctype, orig_size))

    print(f"  Seed contains {len(clean_infos)} entries (after removing old signatures)")

    # Read new DEX
    with open(new_dex, 'rb') as f:
        new_dex_data = f.read()

    print(f"  New DEX size: {len(new_dex_data)} bytes")

    # Write output APK
    with zipfile.ZipFile(out_apk, 'w', compression=zipfile.ZIP_DEFLATED) as zout:
        for name, ctype, orig_size in clean_infos:
            if name == 'classes.dex':
                mi = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 5, 0, 0))
                zout.writestr(mi, new_dex_data)
                print(f"  ✅ Replaced classes.dex")
            else:
                zout.writestr(name, seed_data[name])

    size = os.path.getsize(out_apk)
    print(f"  ✅ Output APK: {size} bytes ({size/1024:.1f} KB)")

if __name__ == '__main__':
    main()
