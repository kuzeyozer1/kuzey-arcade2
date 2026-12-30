"""
Packs a trained Kuzey GPT into one small file the website can load (kuzey-gpt.bin).

Every big table of dials is "quantized": each number is turned into a whole number from -127 to 127 (1 byte)
plus one scale number per row, so the file is about 4 times smaller and the model still works almost the same.

File layout:  "KGPT" | header length (4 bytes) | header (JSON text) | the numbers
usage: python3 export.py <run-folder> <out.bin>
"""
import json, struct, sys
import numpy as np
import torch


def main(run, out):
    ck = torch.load(f"{run}/kuzey_gpt.pt", map_location="cpu")
    log = json.load(open(f"{run}/train_log.json"))
    if log.get("finetuned_from"):  # a fine-tune: put the first training's chart in front, so the chart shows all of it
        import os
        parent = json.load(open(os.path.join(os.path.dirname(log["finetuned_from"]), "train_log.json")))
        off = parent["steps"]
        log["log"] = parent["log"] + [dict(e, step=e["step"] + off, finetune=True) for e in log["log"]]
        log["finetune_steps"], log["steps"] = parent.get("finetune_steps", 0) + log["steps"], off + log["steps"]
    blobs, tensors, off = [], [], 0
    for name, t in ck["model"].items():
        a = t.float().numpy()
        if a.ndim == 2:  # a table: 1 byte per number, plus a scale for each row
            scale = np.abs(a).max(axis=1) / 127 + 1e-12
            q = np.round(a / scale[:, None]).clip(-127, 127).astype(np.int8)
            err = np.abs(q * scale[:, None] - a).mean()
            data = q.tobytes(); pad = (-len(data)) % 4
            blobs += [data, b"\0" * pad, scale.astype(np.float32).tobytes()]
            tensors.append({"name": name, "shape": list(a.shape), "q": off, "s": off + len(data) + pad})
            off += len(data) + pad + 4 * len(scale)
            print(f"{name:32s} {str(list(a.shape)):12s} int8  (average change {err:.5f})")
        else:  # a list (bias or LayerNorm): keep it exact
            blobs.append(a.astype(np.float32).tobytes())
            tensors.append({"name": name, "shape": list(a.shape), "f": off})
            off += 4 * a.size
    header = {"config": {k: log[k] for k in ("layers", "heads", "embd", "context", "params", "steps")} | {"finetune_steps": log.get("finetune_steps", 0)}, "chars": "".join(ck["chars"]),
              "tensors": tensors, "log": [{k: e[k] for k in ("step", "loss", "test", "min") if k in e} | ({"ft": 1} if e.get("finetune") else {}) | ({"sample": e["sample"]} if "sample" in e else {}) for e in log["log"]]}
    h = json.dumps(header, separators=(",", ":")).encode()
    h += b" " * ((-len(h)) % 4)
    with open(out, "wb") as f:
        f.write(b"KGPT" + struct.pack("<I", len(h)) + h)
        for b in blobs: f.write(b)
    print(f"wrote {out}: {8 + len(h) + off:,} bytes")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
