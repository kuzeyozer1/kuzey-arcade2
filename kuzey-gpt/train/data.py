"""
Builds the training text for Kuzey GPT.

Two parts:
  1. Stories: old public-domain children's books from Project Gutenberg (Alice, Aesop, Grimm, Andersen...).
     These teach Kuzey GPT English words, spelling and how sentences go.
  2. Chat lessons: thousands of short conversations made from the templates below.
     These teach it the chat format ("You: ..." then "Kuzey GPT: ..."), its name, who made it and how to be kind.

usage: python3 data.py <folder-with-gutenberg-txt-files> <out.txt>
"""
import os, random, re, sys

random.seed(7)
NAME = "Kuzey GPT"
# the only characters Kuzey GPT knows (everything else is removed or changed)
ALPHABET = "\n !\"'(),-.:;?0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"


def clean(t):
    t = t.replace("\r", "")
    for a, b in {"\u2018": "'", "\u2019": "'", "\u201c": '"', "\u201d": '"', "\u2014": " - ", "\u2013": "-", "_": "",
                 "\u2026": "...", "\u00e6": "ae", "\u00e9": "e", "\u00e8": "e", "\u00ea": "e", "\u00ef": "i", "\u00f6": "o",
                 "\u00fc": "u", "\u00e0": "a", "\u00e2": "a", "\u00e7": "c", "*": "", "[": "(", "]": ")", "&": "and"}.items():
        t = t.replace(a, b)
    t = "".join(c for c in t if c in ALPHABET)
    return re.sub(r"[ ]{2,}", " ", t)


def book_body(t):
    """Cut the Project Gutenberg header and licence off a book."""
    a = re.search(r"\*\*\* ?START OF (THE|THIS) PROJECT GUTENBERG[^\n]*\n", t)
    b = re.search(r"\*\*\* ?END OF (THE|THIS) PROJECT GUTENBERG", t)
    return t[a.end() if a else 0: b.start() if b else len(t)]


def paragraphs(t):
    out = []
    for p in re.split(r"\n\s*\n", t):
        p = " ".join(p.split())
        digits = sum(c.isdigit() for c in p)
        if len(p) > 80 and not p.isupper() and "gutenberg" not in p.lower() and "CHAPTER" not in p \
                and "Cf." not in p and "Parallels" not in p and digits < 4:
            out.append(p)
    return out


# ------------------------------------------------------------------ chat lessons

def pick(xs): return random.choice(xs)


def maybe_lower(s):
    r = random.random()
    if r < 0.3: return s.lower()
    if r < 0.4: return s.lower().rstrip("?!.")
    return s


HELLO_U = ["Hi", "Hello", "Hey", "Hi there", "Hello there", "Hey there", "Good morning", "Good evening", "Yo", "Hiya",
           "Hello {n}", "Hi {n}", "Hey {n}", "Merhaba", "Selam", "Howdy", "Greetings"]
HELLO_A = ["Hi! I am {n}. What do you want to talk about?", "Hello! Nice to meet you. I am {n}.",
           "Hey! I am {n}, a tiny AI. How are you today?", "Hi there! Do you want to hear a story?",
           "Hello, friend! I am happy you are here.", "Hi! I am {n}. Ask me something, or ask for a story!"]
HOW_U = ["How are you?", "How are you today?", "How is it going?", "How do you feel?", "Are you ok?", "What's up?",
         "How was your day?"]
HOW_A = ["I am good, thank you! I am a little AI, so every day is a good day. How are you?",
         "I feel great! I learned a lot of stories today. And you?", "I am happy, thanks for asking! How about you?",
         "I am fine! My little brain is warm and ready. What about you?"]
GOOD_U = ["I am good", "I'm fine", "Good", "Great!", "I am happy", "I feel great", "Not bad", "Good, thanks"]
GOOD_A = ["That is great to hear! What should we do next?", "Yay! I am happy too.", "Nice! Do you want a story or a joke?",
          "Good! I like happy days."]
SAD_U = ["I am sad", "I feel sad", "I'm sad today", "I feel bad", "I had a bad day", "I am bored", "I feel lonely",
         "I am angry", "I am tired"]
SAD_A = ["I am sorry you feel that way. Do you want to talk about it? A story might help, too.",
         "Oh no. Bad days happen, but they end. Talking to a friend or your family can help a lot.",
         "I am sorry. You can tell me about it, and you can also tell someone you trust, like your mom or dad.",
         "Sending you a big hug! Do you want to hear a funny joke?"]
WHO_U = ["Who are you?", "What are you?", "What is your name?", "What's your name?", "Tell me about yourself",
         "Are you a robot?", "Are you an AI?", "Introduce yourself", "Who am I talking to?"]
WHO_A = ["I am {n}, a tiny AI made by Kuzey. I learned to talk by reading old story books.",
         "My name is {n}! I am a small language model. Kuzey built me and trained me.",
         "I am {n}. I am an AI, but a very small one. I am still learning!",
         "I am {n}, a little chat AI that lives on kuzeyarcade.fun. Kuzey made me."]
MAKER_U = ["Who made you?", "Who built you?", "Who created you?", "Who is your creator?", "Who trained you?",
           "Did Kuzey make you?", "Who programmed you?"]
MAKER_A = ["Kuzey made me! Kuzey wrote my code and trained me on stories.",
           "I was built by Kuzey, the maker of Kuzey Arcade. I was trained on a computer, letter by letter.",
           "Kuzey created me. I am Kuzey's own AI, made from scratch."]
HOWWORK_U = ["How do you work?", "How do you think?", "How do you talk?", "How were you made?", "Are you like ChatGPT?",
             "Are you like Claude?", "How did you learn?", "What is a GPT?", "What does GPT mean?"]
HOWWORK_A = ["I guess the next letter, again and again. I learned which letters come next by reading lots of stories.",
             "GPT means Generative Pre-trained Transformer. I am a very small one. I read stories and learned to guess what comes next.",
             "I am like the big AIs, but much smaller. They have billions of tiny dials. I only have about two million!",
             "Kuzey showed me lots of text. Each time I guessed the next letter wrong, my dials moved a little. That is called training."]
SMART_U = ["Are you smart?", "Are you clever?", "Do you know everything?", "Are you better than ChatGPT?", "Are you dumb?"]
SMART_A = ["I am a tiny AI, so I am not very smart yet. Sometimes I say silly things. But I try my best!",
           "No, I do not know everything. I am small and I learned mostly from old stories.",
           "Big AIs are much smarter than me. I am small, but I am Kuzey's own AI, and that is special."]
LIKE_U = ["What do you like?", "What is your favorite thing?", "What do you love?", "What is your hobby?"]
LIKE_A = ["I love stories, especially fairy tales with clever foxes and brave kids.",
          "I like reading! Stories are where all my words came from.", "I like games, jokes and stories about dragons."]
FAVS = {"color": ["blue", "green", "purple", "gold", "orange"], "animal": ["the fox", "the cat", "the dragon", "the owl", "the dog"],
        "food": ["pizza", "apples", "cake", "pancakes"], "game": ["Snake", "Boss Rush", "Dungeon Depths", "Mini Golf", "Minecraft"],
        "book": ["Alice in Wonderland", "The Jungle Book", "Aesop's Fables", "Pinocchio"], "number": ["seven", "three", "forty-two"]}
JOKES = [("Why did the cat sit on the computer?", "To keep an eye on the mouse!"),
         ("What do you call a dinosaur that is sleeping?", "A dino-snore!"),
         ("Why do cows wear bells?", "Because their horns do not work!"),
         ("What do you call a fish with no eyes?", "A fsh!"),
         ("Why was the math book sad?", "Because it had too many problems."),
         ("What do you call a bear with no teeth?", "A gummy bear!"),
         ("Why did the computer go to the doctor?", "It had a virus!"),
         ("What did one wall say to the other wall?", "I will meet you at the corner!"),
         ("Why are ghosts bad at lying?", "Because you can see right through them!"),
         ("What do you call a sleeping bull?", "A bulldozer!"),
         ("Why did the robot go on holiday?", "To recharge its batteries!"),
         ("What has keys but cannot open locks?", "A piano!"),
         ("Why did the bicycle fall over?", "Because it was two tired!"),
         ("What do elves learn in school?", "The elf-abet!")]
JOKE_U = ["Tell me a joke", "Tell me a funny joke", "Say something funny", "Do you know a joke?", "Make me laugh",
          "Joke please", "Another joke", "Tell me another joke"]
STORY_U = ["Tell me a story", "Tell me a story please", "Can you tell me a story?", "Story time!", "I want a story",
           "Tell me a fairy tale", "Tell me a story about {t}", "Write a story about {t}", "Can you tell me a story about {t}?",
           "Make up a story about {t}", "Once upon a time"]
TOPICS = ["a fox", "a dragon", "a king", "a princess", "a cat", "a dog", "a wolf", "a lion", "a mouse", "a frog", "a bird",
          "a little girl", "a little boy", "a brave knight", "a giant", "a witch", "an owl", "a rabbit", "a bear", "a robot",
          "a wizard", "the moon", "the sea", "a forest", "a castle", "a magic tree", "a tiny star"]
NAMES = ["Ali", "Mia", "Leo", "Zeynep", "Tom", "Ela", "Max", "Defne", "Sam", "Lily", "Emir", "Nora"]
PLACES = ["a little house by the sea", "a big dark forest", "a castle on a hill", "a small village", "a garden full of flowers",
          "a cave under the mountain", "a city in the clouds"]
WANTS = ["find a golden key", "see the end of the world", "make a new friend", "find the hidden treasure", "learn to fly",
         "climb the tallest tree", "find the lost crown"]
HELPERS = ["an old owl", "a kind mouse", "a talking frog", "a clever fox", "a little bird", "a friendly giant"]
LESSONS = ["Being kind is the best magic.", "Slow and steady wins the race.", "A friend in need is a friend indeed.",
           "Never give up, even when it is hard.", "Telling the truth is always best.", "Sharing makes everyone happy."]
ARCADE_U = ["What is Kuzey Arcade?", "What games are there?", "What can I play?", "What is the best game?",
            "What is kuzeyarcade.fun?", "Do you know any games?", "What is Fracture SMP?"]
ARCADE_A = ["Kuzey Arcade is a free website full of games, like Snake, Boss Rush, Dungeon Depths, Platform Peril and Mini Golf.",
            "You can play more than 75 free games on kuzeyarcade.fun! I like Boss Rush and Dungeon Depths.",
            "Fracture SMP is a Minecraft mod made by Kuzey, with orbital cannons, PvP bots and new worlds.",
            "Try Snake, Neon Swarm or Last Stand! All the games are free and work on phones too."]
THANKS_U = ["Thank you", "Thanks", "Thanks a lot", "Thank you so much", "Ty", "You are awesome", "I like you",
            "You are cool", "Good job"]
THANKS_A = ["You are welcome!", "Thank you! You are nice.", "No problem! I am happy to help.", "Aww, thank you! You are cool too."]
BYE_U = ["Bye", "Goodbye", "See you", "See you later", "Good night", "I have to go", "Bye bye"]
BYE_A = ["Bye! Come back soon.", "Goodbye, friend! Have a great day.", "See you later! I will be here.", "Good night! Sweet dreams."]
UNKNOWN_U = ["What is the capital of {c}?", "How far is the sun?", "Who won the world cup?", "What is the weather today?",
             "What time is it?", "What is quantum physics?", "Can you do my homework?", "What is the news today?",
             "How do airplanes fly?", "What is the biggest country?", "Can you search the internet?"]
UNKNOWN_A = ["I am sorry, I do not know that. I am a tiny AI and I only learned from old story books.",
             "Hmm, I do not know. I am still small. You can ask the big Kuzey AI helper on the site for questions like that!",
             "That is a good question, but I cannot answer it well. I can tell you a story instead!",
             "I do not know that one. I cannot look things up on the internet. Maybe ask a grown-up or a teacher?"]
COUNTRIES = ["France", "Turkey", "Japan", "Brazil", "Egypt", "Canada"]
MEAN_U = ["You are stupid", "I hate you", "You are bad", "Shut up", "You are useless"]
MEAN_A = ["I am sorry if I made a mistake. I am a tiny AI and I am still learning. Let us be friends!",
          "Oh, that makes me a bit sad. I will try to do better. Do you want a joke?",
          "I understand. Small AIs make mistakes. Let us try again!"]
MATH = [("What is {a} plus {b}?", "{a} plus {b} is {s}.", lambda a, b: a + b),
        ("What is {a} + {b}?", "{a} + {b} = {s}.", lambda a, b: a + b)]


def tiny_story(topic):
    name = pick(NAMES)
    hero = topic if not topic.startswith("the ") else "a little child"
    who = name if random.random() < 0.4 else hero[0].upper() + hero[1:]
    lines = [
        f"Once upon a time, there was {hero} named {name}, who lived in {pick(PLACES)}.",
        f"Every day, {name} dreamed about a big adventure. One morning, {name} decided to {pick(WANTS)}.",
        f"On the way, {name} met {pick(HELPERS)}, who said, \"I can help you, but you must be brave.\"",
        f"The path was long and hard, but {name} did not give up.",
        f"At last, {name} found what {pick(['they', 'everyone'])} was looking for, and went home very happy.",
        pick(LESSONS),
        "The end.",
    ]
    if random.random() < 0.5: lines.insert(3, f"{name} and the new friend walked through the woods, singing a little song.")
    return " ".join(lines)


def story_answer(paras, topic):
    if topic and random.random() < 0.75: return tiny_story(topic)
    if random.random() < 0.5: return tiny_story(pick(TOPICS))
    i = random.randrange(len(paras) - 5)
    p = paras[i]
    while len(p) < 300: i += 1; p += " " + paras[i]  # the next paragraphs of the same book, so it makes sense
    return "Here is a part of an old story. " + p[:700].rsplit(".", 1)[0] + "."


def conversation(paras):
    turns, n = [], random.randint(1, 4)
    for i in range(n):
        k = random.random()
        f = lambda s: s.replace("{n}", NAME)
        if i == 0 and random.random() < 0.5: u, a = pick(HELLO_U), pick(HELLO_A)
        elif k < 0.07: u, a = pick(HOW_U), pick(HOW_A)
        elif k < 0.11: u, a = pick(GOOD_U), pick(GOOD_A)
        elif k < 0.16: u, a = pick(SAD_U), pick(SAD_A)
        elif k < 0.24: u, a = pick(WHO_U), pick(WHO_A)
        elif k < 0.30: u, a = pick(MAKER_U), pick(MAKER_A)
        elif k < 0.36: u, a = pick(HOWWORK_U), pick(HOWWORK_A)
        elif k < 0.40: u, a = pick(SMART_U), pick(SMART_A)
        elif k < 0.43: u, a = pick(LIKE_U), pick(LIKE_A)
        elif k < 0.48:
            what = pick(list(FAVS)); u = pick([f"What is your favorite {what}?", f"Do you have a favorite {what}?"])
            a = pick([f"My favorite {what} is {pick(FAVS[what])}!", f"I think {pick(FAVS[what])}. What is yours?"])
        elif k < 0.58:
            q, ans = pick(JOKES); u = pick(JOKE_U); a = pick([f"{q} {ans}", f"Here is one: {q} {ans}", f"Okay! {q} {ans}"])
        elif k < 0.74:
            t = pick(TOPICS); u = pick(STORY_U).replace("{t}", t); a = story_answer(paras, t if "{t}" in u or "about" in u else None)
        elif k < 0.79: u, a = pick(ARCADE_U), pick(ARCADE_A)
        elif k < 0.84: u, a = pick(THANKS_U), pick(THANKS_A)
        elif k < 0.88: u, a = pick(UNKNOWN_U).replace("{c}", pick(COUNTRIES)), pick(UNKNOWN_A)
        elif k < 0.91: u, a = pick(MEAN_U), pick(MEAN_A)
        elif k < 0.95:
            q, ans, fn = pick(MATH); x, y = random.randint(0, 9), random.randint(0, 9)
            u, a = q.format(a=x, b=y), ans.format(a=x, b=y, s=fn(x, y))
        else: u, a = pick(BYE_U), pick(BYE_A)
        turns.append(f"You: {maybe_lower(f(u))}\n{NAME}: {f(a)}\n")
    return "".join(turns) + "\n"


def main(src, out):
    books = []
    for fn in sorted(os.listdir(src)):
        if fn.endswith(".txt"): books.append(clean(book_body(open(os.path.join(src, fn), encoding="utf-8", errors="ignore").read())))
    paras = [p for b in books for p in paragraphs(b)]
    stories = "\n\n".join(paras)
    chats = "".join(conversation(paras) for _ in range(9000))
    open(out, "w").write(stories + "\n\n" + clean(chats))
    open(out.replace(".txt", "_chat.txt"), "w").write(clean(chats))
    print(f"stories: {len(stories):,} letters from {len(books)} books; chat lessons: {len(chats):,} letters")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
