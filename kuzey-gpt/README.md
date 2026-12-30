# Kuzey GPT

Kuzey's own tiny AI: a GPT (Generative Pre-trained Transformer) written from scratch and trained on old
public-domain children's books from Project Gutenberg, plus chat lessons. It runs completely inside the browser.

- `index.html`: the chat page with the calculator tool (kuzeyarcade.fun/kuzey-gpt/). Shows the next-letter guesses, a creativity slider and the training chart.
- `gpt.js`: the GPT engine in plain JavaScript (attention, MLP, LayerNorm, sampling). No libraries.
- `kuzey-gpt.bin`: the trained brain (int8 weights + a JSON header with the alphabet, size and training log).
- `train/data.py`: builds the training text (stories + generated chat conversations).
- `train/train.py`: the model and the training loop (PyTorch, runs on a normal CPU).
- `train/export.py`: packs a trained model into `kuzey-gpt.bin`.

Train it again:

```
pip install torch numpy
# download some books as .txt files from gutenberg.org into books/
python3 train/data.py books/ train.txt
python3 train/train.py train.txt run 75      # 75 minutes
python3 train/export.py run kuzey-gpt.bin
```

Teach a trained brain new lessons (fine-tuning: it keeps what it knows and practises more, much faster than from zero):

```
python3 train/data.py books/ train2.txt               # make new lessons
KGPT_LR_DIV=2 python3 train/train.py train2.txt run2 60 run/kuzey_gpt.pt
python3 train/export.py run2 kuzey-gpt.bin            # the chart shows both trainings
```

`KGPT_LR_DIV` sets how much smaller the nudges are than in normal training (default 5; smaller numbers learn the new
lessons faster but forget more of the old ones).

## The calculator tool

Kuzey GPT is too small to do math in its head. When a message has a sum in it (like `12 times 7`, `25+17` or `100 / 4`),
the page works it out with a real calculator and writes `(calculator: 84)` at the start of Kuzey GPT's answer. The
lessons taught it to read that number and answer in a sentence. Big AIs use tools in the same way.
