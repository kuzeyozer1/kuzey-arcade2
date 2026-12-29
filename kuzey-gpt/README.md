# Kuzey GPT

Kuzey's own tiny AI: a GPT (Generative Pre-trained Transformer) written from scratch and trained on old
public-domain children's books from Project Gutenberg, plus chat lessons. It runs completely inside the browser.

- `index.html`: the chat page (kuzeyarcade.fun/kuzey-gpt/). Shows the next-letter guesses, a creativity slider and the training chart.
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
