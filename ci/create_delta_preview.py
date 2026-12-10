#!/usr/bin/env python3
"""Build and verify a compact VideoGrab APK delta preview.

The preview is not a standalone APK. The app's DeltaPatch engine reconstructs
the target APK from the exact base APK; Android still enforces matching signing
certificates when installing that reconstructed APK.
"""
import argparse
import gzip
import hashlib
import json
import pathlib
import re
import struct
import subprocess
import tempfile
import zipfile

def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def apk_cert(path, apksigner):
    result = subprocess.check_output(
        [apksigner, "verify", "--print-certs", str(path)],
        text=True,
        stderr=subprocess.STDOUT,
    )
    for line in result.splitlines():
        if "Signer #1 certificate SHA-256 digest:" in line:
            return line.split(":", 1)[1].strip().lower()
    raise RuntimeError("Could not read APK signing certificate: " + str(path))

def apk_info(path, aapt):
    result = subprocess.check_output([aapt, "dump", "badging", str(path)], text=True)
    match = re.search(r"package: name='([^']+)' versionCode='(\\d+)' versionName='([^']*)'", result)
    if not match:
        raise RuntimeError("Could not read APK package/version: " + str(path))
    return {"package": match.group(1), "version_code": int(match.group(2)), "version_name": match.group(3)}

def ranges(path):
    size = path.stat().st_size
    with zipfile.ZipFile(path) as archive:
        cuts = sorted(set([0, size, archive.start_dir] +
                          [item.header_offset for item in archive.infolist()]))
    for left, right in zip(cuts, cuts[1:]):
        for start in range(left, right, 65536):
            yield start, min(65536, right - start)

def make_patch(base, target, output):
    index = {}
    with open(base, "rb") as source:
        for start, length in ranges(base):
            source.seek(start)
            block = source.read(length)
            index[(hashlib.sha256(block).digest(), length)] = start
    with open(target, "rb") as source, gzip.open(output, "wb", compresslevel=6) as patch:
        patch.write(b"VGD1" + struct.pack(">Q", target.stat().st_size))
        for start, length in ranges(target):
            source.seek(start)
            block = source.read(length)
            old_offset = index.get((hashlib.sha256(block).digest(), length))
            if old_offset is not None:
                patch.write(struct.pack(">BQI", 1, old_offset, length))
            else:
                patch.write(struct.pack(">BI", 2, length) + block)
        patch.write(b"\0")

def verify_reconstruction(base, patch_path, target):
    with tempfile.NamedTemporaryFile(prefix="videograb-delta-check-", delete=False) as tmp:
        reconstructed = pathlib.Path(tmp.name)
    try:
        written = 0
        with open(base, "rb") as source, gzip.open(patch_path, "rb") as patch, open(reconstructed, "wb") as out:
            if patch.read(4) != b"VGD1":
                raise RuntimeError("Invalid delta header")
            expected = struct.unpack(">Q", patch.read(8))[0]
            while True:
                opcode = patch.read(1)
                if opcode == b"\0":
                    break
                if opcode == b"\1":
                    offset, length = struct.unpack(">QI", patch.read(12))
                    source.seek(offset)
                    block = source.read(length)
                elif opcode == b"\2":
                    length = struct.unpack(">I", patch.read(4))[0]
                    block = patch.read(length)
                else:
                    raise RuntimeError("Invalid delta command")
                if len(block) != length or written + length > expected:
                    raise RuntimeError("Truncated or oversized delta")
                out.write(block)
                written += length
            if patch.read(1) or written != expected:
                raise RuntimeError("Delta has trailing data or wrong output size")
        if sha(reconstructed) != sha(target):
            raise RuntimeError("Reconstructed APK SHA-256 does not match target")
    finally:
        reconstructed.unlink(missing_ok=True)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--target", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--apksigner", required=True)
    parser.add_argument("--aapt", required=True)
    args = parser.parse_args()
    base, target, output = map(pathlib.Path, (args.base, args.target, args.output))
    base_cert = apk_cert(base, args.apksigner)
    target_cert = apk_cert(target, args.apksigner)
    base_info = apk_info(base, args.aapt)
    target_info = apk_info(target, args.aapt)
    make_patch(base, target, output)
    verify_reconstruction(base, output, target)
    version_compatible = (
        base_info["package"] == target_info["package"] and
        target_info["version_code"] > base_info["version_code"]
    )
    signature_compatible = base_cert == target_cert
    metadata = {
        "format": "VideoGrab DeltaPatch VGD1",
        "base_apk": base.name,
        "target_apk": target.name,
        "base_package": base_info["package"],
        "target_package": target_info["package"],
        "base_version_code": base_info["version_code"],
        "target_version_code": target_info["version_code"],
        "base_version_name": base_info["version_name"],
        "target_version_name": target_info["version_name"],
        "base_sha256": sha(base),
        "target_sha256": sha(target),
        "delta_sha256": sha(output),
        "base_size": base.stat().st_size,
        "target_size": target.stat().st_size,
        "delta_size": output.stat().st_size,
        "base_certificate_sha256": base_cert,
        "target_certificate_sha256": target_cert,
        "signature_compatible": signature_compatible,
        "version_compatible": version_compatible,
        "reconstruction_verified": True,
        "installable_as_android_update": signature_compatible and version_compatible,
        "note": "The delta is not an APK installer. The app must reconstruct the APK and Android requires matching signing certificates.",
    }
    pathlib.Path(args.metadata).write_text(json.dumps(metadata, indent=2) + "\n")
    print(json.dumps(metadata, indent=2))
    if output.stat().st_size >= target.stat().st_size:
        print("WARNING: delta is not smaller than the full APK")

if __name__ == "__main__":
    main()
