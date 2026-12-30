"""
Kuzey GPT: a tiny GPT (Generative Pre-trained Transformer), written from scratch.

It reads text one LETTER at a time and learns to guess the next letter.
After lots of practice, guessing the next letter again and again writes whole words and sentences.

How a GPT guesses the next letter:
  1. Embedding: every letter becomes a list of numbers (a "vector"), plus numbers for WHERE it is in the text.
  2. Blocks (we have N_LAYER of them). Each block has:
       - Attention: every letter looks back at the letters before it and picks the important ones.
         ("Kuzey G" -> the letter after G is probably P, because "Kuzey GPT" was seen many times.)
       - MLP: a small thinking step for each letter on its own.
  3. Head: turns the numbers back into a score for every letter in the alphabet. The highest score is the best guess.

Training: show it real text, see how wrong its guesses were ("loss"), and nudge every dial a tiny bit
so it is less wrong next time. Repeat thousands of times.

usage: python3 train.py <train.txt> <out-folder> [minutes] [start-brain.pt]
  With a start brain it FINE-TUNES: it keeps everything that brain already learned and only practises a bit more
  (with smaller nudges), which is much faster than learning from zero.
"""
import json, math, os, sys, time
import torch
import torch.nn as nn
import torch.nn.functional as F

# ---- the size of the brain ----
N_LAYER = 6      # how many blocks
N_HEAD = 4       # attention heads per block (each looks for different things)
N_EMBD = 256     # numbers per letter
CONTEXT = 192    # how many letters it can look back at
BATCH = 32       # pieces of text per practice step
LR = 1.5e-3       # learning rate: how big each nudge is

torch.manual_seed(1)
torch.set_num_threads(os.cpu_count() or 4)


class Attention(nn.Module):
    def __init__(self):
        super().__init__()
        self.qkv = nn.Linear(N_EMBD, 3 * N_EMBD)   # query (what am I looking for), key (what do I have), value (what I pass on)
        self.proj = nn.Linear(N_EMBD, N_EMBD)

    def forward(self, x):
        B, T, C = x.shape
        q, k, v = self.qkv(x).split(N_EMBD, dim=2)
        q, k, v = (t.view(B, T, N_HEAD, C // N_HEAD).transpose(1, 2) for t in (q, k, v))
        y = F.scaled_dot_product_attention(q, k, v, is_causal=True)  # causal: a letter can only look BACK, never at the future
        return self.proj(y.transpose(1, 2).reshape(B, T, C))


class Block(nn.Module):
    def __init__(self):
        super().__init__()
        self.ln1, self.attn = nn.LayerNorm(N_EMBD), Attention()
        self.ln2 = nn.LayerNorm(N_EMBD)
        self.fc, self.out = nn.Linear(N_EMBD, 4 * N_EMBD), nn.Linear(4 * N_EMBD, N_EMBD)

    def forward(self, x):
        x = x + self.attn(self.ln1(x))                                           # look at other letters
        return x + self.out(F.gelu(self.fc(self.ln2(x)), approximate="tanh"))   # think about it


class KuzeyGPT(nn.Module):
    def __init__(self, vocab):
        super().__init__()
        self.tok = nn.Embedding(vocab, N_EMBD)       # letter -> numbers
        self.pos = nn.Embedding(CONTEXT, N_EMBD)     # position -> numbers
        self.blocks = nn.ModuleList(Block() for _ in range(N_LAYER))
        self.ln = nn.LayerNorm(N_EMBD)
        self.head = nn.Linear(N_EMBD, vocab)         # numbers -> a score for each letter

    def forward(self, idx, targets=None):
        x = self.tok(idx) + self.pos(torch.arange(idx.shape[1]))
        for b in self.blocks: x = b(x)
        logits = self.head(self.ln(x))
        loss = None if targets is None else F.cross_entropy(logits.view(-1, logits.size(-1)), targets.view(-1))
        return logits, loss

    @torch.no_grad()
    def write(self, idx, n, temp=0.8):
        for _ in range(n):
            logits, _ = self(idx[:, -CONTEXT:])
            p = F.softmax(logits[:, -1] / temp, dim=-1)
            idx = torch.cat([idx, torch.multinomial(p, 1)], 1)
        return idx


def main(path, out, minutes, init=None):
    os.makedirs(out, exist_ok=True)
    text = open(path).read()
    chars = sorted(set(text))
    start = torch.load(init, map_location="cpu") if init else None
    if start:  # a fine-tune must use exactly the same letters as the brain it starts from
        assert set(chars) <= set(start["chars"]), "new letters in the text: " + str(set(chars) - set(start["chars"]))
        chars = start["chars"]
    stoi = {c: i for i, c in enumerate(chars)}
    data = torch.tensor([stoi[c] for c in text], dtype=torch.long)
    split = int(len(data) * 0.97)
    train, test = data[:split], data[split:]   # we keep some text hidden, to check it really learned and did not just memorise

    def batch(d):
        ix = torch.randint(len(d) - CONTEXT - 1, (BATCH,))
        return torch.stack([d[i:i + CONTEXT] for i in ix]), torch.stack([d[i + 1:i + CONTEXT + 1] for i in ix])

    model = KuzeyGPT(len(chars))
    lr_max = LR
    if start:
        model.load_state_dict(start["model"])
        lr_max = LR / float(os.environ.get("KGPT_LR_DIV", "5"))  # smaller nudges, so it keeps what it knows
    n_params = sum(p.numel() for p in model.parameters())
    print(f"Kuzey GPT has {n_params:,} dials (parameters) and knows {len(chars)} letters", flush=True)
    opt = torch.optim.AdamW(model.parameters(), lr=LR, weight_decay=0.05)
    end = time.time() + minutes * 60
    total = None  # number of steps, guessed after a warm-up so the learning rate can slow down near the end
    log, step, t0 = [], 0, time.time()
    while True:
        if total is None and step == 30: total = int(30 * (end - t0) / (time.time() - t0))
        if total is not None and step >= total: break
        frac = step / total if total else 0
        lr = lr_max * min(1, (step + 1) / 100) * (0.1 + 0.9 * 0.5 * (1 + math.cos(math.pi * frac)))
        for g in opt.param_groups: g["lr"] = lr
        x, y = batch(train)
        _, loss = model(x, y)
        opt.zero_grad(); loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        opt.step()
        if step % 100 == 0:
            model.eval()
            with torch.no_grad(): tl = sum(model(*batch(test))[1].item() for _ in range(5)) / 5
            model.train()
            log.append({"step": step, "loss": round(loss.item(), 3), "test": round(tl, 3), "min": round((time.time() - t0) / 60, 1)})
            print(f"step {step}/{total}  loss {loss.item():.3f}  test {tl:.3f}  ({(time.time() - t0) / 60:.1f} min)", flush=True)
            if step % 500 == 0:
                model.eval()
                start = torch.tensor([[stoi[c] for c in "You: hi\nKuzey GPT:"]])
                s = "".join(chars[i] for i in model.write(start, 120)[0].tolist())
                print("   sample:", s.replace("\n", " | "), flush=True)
                log[-1]["sample"] = s
                model.train()
                torch.save({"model": model.state_dict(), "chars": chars}, f"{out}/kuzey_gpt.pt")
        step += 1
    torch.save({"model": model.state_dict(), "chars": chars}, f"{out}/kuzey_gpt.pt")
    json.dump({"finetuned_from": init, "params": n_params, "chars": "".join(chars), "layers": N_LAYER, "heads": N_HEAD, "embd": N_EMBD,
               "context": CONTEXT, "steps": step, "log": log}, open(f"{out}/train_log.json", "w"), indent=1)
    print("done", step, "steps", flush=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 45, sys.argv[4] if len(sys.argv) > 4 else None)
