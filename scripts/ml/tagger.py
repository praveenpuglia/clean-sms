#!/usr/bin/env python3
"""Train and score the Highlights SMS tagger from mined bank templates. Standard library only.

  scripts/ml/tagger.py evaluate scripts/ml/private/templates.json   # scores on banks the model never saw
  scripts/ml/tagger.py train scripts/ml/private/templates.json app/src/main/assets/sms_tagger.json

The templates come from the debug "Export bank templates" screen: each bank's fixed wording with named
slots and no values. Training messages are those templates filled with made-up values, so no real SMS
is used. The model is an averaged perceptron: a greedy tagger that marks each word as amount, account,
party, balance, date, reference or nothing, and a classifier for what kind of message it is.
"""
import collections
import datetime
import json
import math
import multiprocessing
import random
import re
import sys

TOKEN = re.compile(r"[A-Za-z]+|\d+(?:[.,]\d+)*|[^\sA-Za-z\d]")
FIELDS = {"amount": "AMOUNT", "balance": "BALANCE", "account": "ACCOUNT", "counterparty": "PARTY", "date": "DATE", "reference": "REF"}
TAGS = ["O"] + sorted(set(FIELDS.values()))
OTHER = "other"

# ---------------------------------------------------------------- manual labels

# Templates the rules couldn't read, labelled by hand: kind, then one label per slot in order ("-" keeps the
# mined label). Keyed by bank and the start of the template's preview.
OVERRIDES = {
    "hdfc_bank|Payment Successful!⏎Rs. {number} from A/c XX{number} to {text}": ("transaction debit account", ["amount", "account", "counterparty", "-"]),
    "hdfc_bank|AutoPay (E-mandate) Success!⏎For ": ("transaction debit card", ["amount", "date", "account", "-", "-"]),
    "idfc_first|Thank you for payment of INR {number} towards your ": ("transaction credit card bill", ["amount", "-", "account", "date"]),
    "indian_bank|Your A/c XXXXXX{number} is debited for Rs. {number} to the credit": ("transaction debit account", ["account", "amount", "-", "reference", "-"]),
    # The amount and the word after it vary together ("499 On" / "499 From"), so they were mined as one slot
    "hdfc_bank|{text} Rs.{code} HDFC Bank Card {account} At {counterparty}": ("transaction debit card", ["-", "amount+word", "-", "-", "-", "-", "-", "-", "-"]),
    # Bank of Baroda (second phone): "Dr." / "Cr." for debit and credit
    "bank_of_baroda|Rs.{number} Dr. from A/C XXXXXX{number} and Cr. to {vpa}": ("transaction debit account", ["amount", "account", "counterparty", "-", "reference", "balance", "date", "-"]),
    "bank_of_baroda|Dear BOB UPI User: Your account is credited with INR {number}": ("transaction credit account", ["amount", "-", "reference", "-", "balance"]),
    # Third phone: FASTag tolls name a vehicle, not an account; Axis mandate debits name no account number
    "icici_bank|Rs.{number} paid at {text} for ": ("transaction debit account", ["amount", "counterparty", "-", "-", "-", "balance", "-"]),
    "axis_bank|Your A/c has been debited towards {text} for INR {number} on {date}": ("transaction debit account", ["counterparty", "amount", "date"]),
    "idfc_first|Your a/c no. TxnToAccount is credited by Rs. {number} on {date} by": ("transaction credit account", ["amount", "date", "-", "reference"]),
}

# ---------------------------------------------------------------- made-up values

FIRST = "Ravi Priya Amit Neha Rahul Sneha Arjun Kavya Vikram Ananya Suresh Lakshmi Imran Fatima John Mary Deepak Pooja Karthik Divya Manoj Sunita Rohan Meera Asha Gopal Farhan Zoya Harpreet Tenzin".split()
LAST = "Kumar Sharma Patel Reddy Iyer Nair Singh Das Gupta Khan Fernandes Rao Joshi Menon Banerjee Verma Shah Pillai Bhat Ghosh".split()
BRANDS = ("Swiggy Zomato Amazon Flipkart Myntra BigBasket Blinkit Zepto Uber Ola Rapido Netflix Spotify Airtel Jio BESCOM Tata Reliance "
          "DMart Croma Decathlon IRCTC MakeMyTrip Cleartrip Apollo Medplus Nykaa Ajio Lenskart BookMyShow PVR Starbucks Dominos KFC Shell "
          "BPCL HPCL IndianOil Google Apple Adobe Paytm PhonePe CRED Groww Zerodha Urban Company Cult Acme Globex Initech Hooli Wayne").split()
SUFFIX = ["", "", "", " PVT LTD", " LIMITED", " INDIA", " IN", " RETAIL", " STORE", " ENTERPRISES", " TECHNOLOGIES PRIVATE LIMITED", " PAY IN E", " SERVICES", " FOODS"]
HANDLES = ["okaxis", "okhdfcbank", "okicici", "oksbi", "ybl", "paytm", "ibl", "axl", "upi", "apl"]
WORDS = ("please note your request account service update details payment card limit offer reward points statement amount "
         "branch customer savings current loan mandate autopay merchant transfer online mobile banking fee charges annual").split()


def shape(text):
    """"29-Nov-26" → "99-Xxx-99", as the export writes slot shapes."""
    return "".join("9" if c.isdigit() else "X" if c.isupper() else "x" if c.isalpha() else c for c in text[:24])


def fill_shape(s, rng):
    return "".join(rng.choice("0123456789") if c == "9" else rng.choice("ABCDEFGHJKLMNPRSTUVWXYZ") if c == "X"
                   else rng.choice("abcdefghijkmnprstuvwxyz") if c == "x" else c for c in s)


def money(s, rng):
    rupees = int(math.exp(rng.uniform(0, math.log(300000))))
    paise = rng.choice([0, 0, rng.randrange(100)])
    if "," in s:
        if rng.random() < 0.7:  # Indian grouping: 1,23,456
            head, tail = str(rupees)[:-3], str(rupees)[-3:]
            head = re.sub(r"(\d)(?=(\d\d)+$)", r"\1,", head)
            text = f"{head},{tail}" if head else tail
        else:
            text = f"{rupees:,}"
    else:
        text = str(rupees)
    return text + (f".{paise:02d}" if re.search(r"\.9+$", s) or (not s and rng.random() < 0.5) else "")


DATE_FORMATS = ["%d-%m-%y", "%d-%m-%Y", "%d/%m/%y", "%d/%m/%Y", "%d-%b-%y", "%d-%b-%Y", "%d %b %Y", "%Y-%m-%d", "%d%b%y",
                "%d-%b-%y %H:%M", "%d/%m/%y %H:%M", "%Y-%m-%d:%H:%M:%S", "%d-%m-%Y %H:%M:%S", "%d.%m.%y", "%d-%m", "%d %b, %Y",
                "%d-%b-%Y %I:%M %p", "%d/%m/%Y %H:%M", "%d-%m-%Y %H:%M", "%d %b %Y %H:%M", "%d-%b", "%d %b", "%d/%b/%Y", "%d/%b/%y", "%d-%b-%Y %H:%M:%S", "%d%b%Y", "%b %d"]


def date(s, rng):
    when = datetime.datetime(2026, 1, 1) + datetime.timedelta(minutes=rng.randrange(365 * 24 * 60))
    fits = []
    for f in DATE_FORMATS:
        for text in (when.strftime(f), when.strftime(f).upper()):
            if shape(text) == s:
                fits.append(text)
    return rng.choice(fits) if fits else when.strftime(rng.choice(DATE_FORMATS)) if not s else fill_shape(s, rng)


def party(s, rng):
    pick = rng.random()
    if "@" in s or pick < 0.2:
        name = rng.choice([rng.choice(FIRST).lower() + rng.choice(["", ".", "_"]) + rng.choice(LAST).lower()[:rng.randrange(1, 6)],
                           str(rng.randrange(6000000000, 9999999999)), f"paytmqr{rng.randrange(10**5, 10**9)}", f"q{rng.randrange(10**8, 10**9)}"])
        return f"{name}@{rng.choice(HANDLES)}"
    text = f"{rng.choice(FIRST)} {rng.choice(LAST)}" if pick < 0.55 else rng.choice(BRANDS) + rng.choice(SUFFIX)
    if rng.random() < 0.08:
        text = rng.choice(["AMZ*", "RSP*", "PYU*", "UPI-"]) + text
    upper = sum(c == "X" for c in s) > sum(c == "x" for c in s)
    return text.upper() if upper or rng.random() < 0.3 else text


def filler_words(s, rng):
    count = max(1, len(s.split())) if s else rng.randrange(1, 3)
    text = " ".join(rng.choice(WORDS) for _ in range(count))
    return text.upper() if s[:1] == "X" and s[1:2] in ("X", "") else text.title() if s[:1] == "X" else text


def fill(label, s, rng):
    if label in ("amount", "balance"):
        return money(s, rng)
    if label == "date":
        return date(s, rng)
    if label == "time":
        return rng.choice([f"{rng.randrange(24):02d}:{rng.randrange(60):02d}", f"{rng.randrange(1, 13):02d}:{rng.randrange(60):02d} {rng.choice(['AM', 'PM'])}"])
    if label == "counterparty":
        return party(s, rng)
    if label in ("text", "hidden"):
        return filler_words(s, rng)
    if label == "vpa":
        return party("@", rng)
    if label == "email":
        return f"{rng.choice(FIRST).lower()}{rng.randrange(99)}@example.com"
    if label == "empty":
        return ""
    return fill_shape(s, rng) if s else str(rng.randrange(10**3, 10**12))  # account, reference, number, code


# Rewordings of a bank's fixed text, so the model learns the slot's surroundings rather than one bank's spelling
SUBS = [
    (re.compile(r"\b(?:A/c|A/C|a/c|Acct|AC)(?=[ .:*]|$)"), ["A/c", "A/C", "a/c", "Acct", "AC", "Account", "account"]),
    (re.compile(r"(?:Rs\.?|INR|₹) ?$"), ["Rs.", "Rs ", "INR ", "Rs. ", "₹", "INR"]),
    (re.compile(r"\b(?:Avl Bal|Avl bal|Available balance|Avbl Bal|Bal)\b"), ["Avl Bal", "Available balance", "Avbl Bal", "Bal", "Avl bal"]),
    (re.compile(r"\bdebited\b"), ["debited", "DEBITED", "deducted"]),
    (re.compile(r"\bcredited\b"), ["credited", "CREDITED"]),
    (re.compile(r"\bending\b"), ["ending", "ending with", "ending in", "no."]),
    (re.compile(r"\bon\b"), ["on", "on", "On", "dated"]),
]


DEBIT_VERBS = re.compile(r"\b(?:debited|spent|sent|paid|deducted|withdrawn|used)\b", re.I)
CREDIT_VERBS = re.compile(r"\b(?:credited|received|deposited)\b", re.I)


def reword(text, rng, kind=""):
    """Swaps in other banks' spellings and, for transactions, other verbs that mean the same."""
    if " debit" in kind and rng.random() < 0.3:
        text = DEBIT_VERBS.sub(lambda m: rng.choice(["debited", "spent", "sent", "paid", "deducted"]), text)
    if " credit" in kind and rng.random() < 0.3:
        text = CREDIT_VERBS.sub(lambda m: rng.choice(["credited", "received", "deposited"]), text)
    for pattern, options in SUBS:
        if rng.random() < 0.35:
            text = pattern.sub(lambda _: rng.choice(options), text)
    return text


# ---------------------------------------------------------------- templates → labelled messages

def preview(t):
    return "".join(p["sep"] + (p["text"] if "text" in p else "{%s}" % p["slot"]) for p in t["parts"]).replace("\n", "⏎").strip()


def prepared(templates):
    """Each template with its final kind and slot labels, overrides applied."""
    out = []
    for t in templates:
        kind = t["kind"] if t["kind"].startswith("transaction") else OTHER
        labels = [p["slot"] for p in t["parts"] if "slot" in p]
        for key, (k, override) in OVERRIDES.items():
            bank, start = key.split("|", 1)
            if t["institution"] == bank and preview(t).startswith(start):
                kind = k
                labels = [mine if new == "-" else new for mine, new in zip(labels, override + ["-"] * len(labels))]
        out.append(dict(t, kind=kind, labels=labels))
    return out


def render(t, rng, augment=True):
    """One made-up message from template [t]: its words, a tag per word, and its kind."""
    text, spans, run, slot = "", [], "", 0
    for p in t["parts"] + [None]:
        if p is not None and "text" in p:
            run += p["sep"] + p["text"]
            continue
        text += reword(run, rng, t["kind"]) if augment else run
        run = ""
        if p is None:
            break
        sep = " " if augment and p["sep"] == "\n" and rng.random() < 0.3 else p["sep"]
        label = t["labels"][slot]
        slot += 1
        if label == "amount+word":
            value, after = money("9.99", rng), " " + rng.choice(["On", "From", "at"])
            label = "amount"
        else:
            value, after = fill(label, p.get("shape", ""), rng), ""
        text += sep
        if value and label in FIELDS:
            spans.append((len(text), len(text) + len(value), FIELDS[label]))
        text += value + after
    if augment and rng.random() < 0.08:
        text = text.upper()
    tokens = [(m.group(), m.start()) for m in TOKEN.finditer(text)]
    tags = [next((tag for s, e, tag in spans if s <= start < e), "O") for _, start in tokens]
    words = [w for w, _ in tokens]
    return words, normalise(words, tags), t["kind"]


def samples(templates, rng, per_template):
    out = []
    for t in templates:
        n = per_template(t)
        out += [render(t, rng) for _ in range(n)]
    return out


def normalise(words, tags):
    """One convention for both datasets: a field is its first mention only ("SMS BLOCK 4521" in a footer is
    not the account again), and numeric fields cover only the words with digits ("XX" in "XX4521" is not)."""
    seen, out, i = set(), list(tags), 0
    while i < len(out):
        t = out[i]
        j = i
        while j < len(out) and out[j] == t:
            j += 1
        if t not in (None, "O"):
            for k in range(i, j):
                if t in seen or (t in ("ACCOUNT", "AMOUNT", "BALANCE", "REF") and not any(c.isdigit() for c in words[k])):
                    out[k] = "O"
            seen.add(t)
        i = j
    return out


# ---------------------------------------------------------------- public synthetic data

MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"}


def number(word):
    try:
        return float(word.replace(",", ""))
    except ValueError:
        return None


def load_finndot(path):
    """finndot/finnai-slm-data (Apache-2.0, synthetic): SMS with gold amount, merchant, account and balance.
    Those become tags; dates and references aren't labelled there, so number-like words outside the gold
    fields are left unlabelled (None) rather than taught as "nothing". Returns (words, tags, None, bank)."""
    out = []
    for line in open(path):
        row = json.loads(line)
        if row.get("task") != "sms" or not row.get("sms"):
            continue
        sms, gold = row["sms"], row.get("gold") or {}
        tokens = [(m.group(), m.start(), m.end()) for m in TOKEN.finditer(sms)]
        tags = ["O" if not any(c.isdigit() for c in w) and w.lower()[:3] not in MONTHS else None for w, _, _ in tokens]
        ok = True
        amount, balance = number(gold.get("amount") or ""), number(gold.get("balance") or "")
        used = set()
        for value, field in ((amount, "AMOUNT"), (balance, "BALANCE")):
            if value is None:
                continue
            hit = next((i for i, (w, _, _) in enumerate(tokens) if i not in used and number(w) == value), None)
            if hit is None:
                ok = False
            else:
                tags[hit] = field
                used.add(hit)
        account = (gold.get("account") or "").strip()
        if account:
            hit = next((i for i, (w, _, _) in enumerate(tokens) if i not in used and w.isdigit() and len(w) >= 3 and (w.endswith(account) or account.endswith(w))), None)
            if hit is None:
                ok = False
            else:
                tags[hit] = "ACCOUNT"
        merchant = (gold.get("merchant") or "").strip()
        if merchant:
            at = sms.lower().find(merchant.lower())
            if at < 0:
                ok = False
            else:
                for i, (_, start, _) in enumerate(tokens):
                    if at <= start < at + len(merchant):
                        tags[i] = "PARTY"
        for i in range(1, len(tokens) - 1):  # "-" and ":" inside an unlabelled date or time
            if tags[i] == "O" and not tokens[i][0][0].isalnum() and tags[i - 1] is None and tags[i + 1] is None:
                tags[i] = None
        if ok:
            words = [w for w, _, _ in tokens]
            kind = OTHER
            if gold.get("type"):
                direction = "credit" if gold["type"] == "INCOME" else "debit"
                kind = f"transaction {direction} {'card' if re.search(r'(?i)card', sms) else 'account'}"
            out.append((words, normalise(words, tags), kind, row.get("bank") or ""))
    return out


# ---------------------------------------------------------------- the model

def short_shape(w):
    """"1,250.00" → "9,9.9", "XX1234" → "X9": shape with runs collapsed, so all amounts look alike."""
    return re.sub(r"(.)\1+", r"\1", shape(w))


def word_feature(w):
    return short_shape(w) if any(c.isdigit() for c in w) else w.lower()


CURRENCY = {"rs", "inr", "₹"}


def token_features(words, i, prev, prev2):
    def at(j):
        return word_feature(words[j]) if 0 <= j < len(words) else "<s>" if j < 0 else "</s>"
    w, lw = words[i], word_feature(words[i])
    left = next((word_feature(words[j]) for j in range(i - 1, max(-1, i - 4), -1) if words[j][0].isalpha()), "<s>")
    money_before = any(words[j].lower() in CURRENCY for j in range(max(0, i - 2), i))
    return [
        "b", "w=" + lw, "s=" + short_shape(w), "p3=" + lw[:3], "x3=" + lw[-3:], "cur=" + str(money_before) + "|" + short_shape(w),
        "len=" + str(min(len(w), 8)) + "|" + ("9" if w[0].isdigit() else "a"),
        "w-1=" + at(i - 1), "w-2=" + at(i - 2), "w+1=" + at(i + 1), "w+2=" + at(i + 2),
        "w-1w=" + at(i - 1) + "|" + lw, "w-2w-1=" + at(i - 2) + "|" + at(i - 1), "w+1w+2=" + at(i + 1) + "|" + at(i + 2),
        "left=" + left, "t-1=" + prev,
        "t-2t-1=" + prev2 + "|" + prev, "t-1w=" + prev + "|" + lw, "t-1w-1=" + prev + "|" + at(i - 1),
    ]


def message_features(words):
    lw = [word_feature(w) for w in words if w[0].isalnum()]
    return ["b"] + ["w=" + w for w in lw] + ["ww=" + a + "|" + b for a, b in zip(lw, lw[1:])]


class Perceptron:
    """Averaged perceptron: weights[feature][class]."""

    def __init__(self, classes):
        self.classes, self.weights, self.totals, self.stamps, self.i = classes, {}, collections.Counter(), collections.Counter(), 0

    def scores(self, features):
        s = dict.fromkeys(self.classes, 0.0)
        for f in features:
            for c, w in self.weights.get(f, {}).items():
                s[c] += w
        return s

    def predict(self, features):
        s = self.scores(features)
        return max(self.classes, key=lambda c: (s[c], c))

    def update(self, truth, guess, features):
        self.i += 1
        if truth == guess:
            return
        for f in features:
            ws = self.weights.setdefault(f, {})
            for c, delta in ((truth, 1.0), (guess, -1.0)):
                w = ws.get(c, 0.0)
                self.totals[(f, c)] += (self.i - self.stamps[(f, c)]) * w
                self.stamps[(f, c)] = self.i
                ws[c] = w + delta

    def average(self):
        for f, ws in self.weights.items():
            for c, w in list(ws.items()):
                total = self.totals[(f, c)] + (self.i - self.stamps[(f, c)]) * w
                avg = round(total / self.i, 3)
                if avg:
                    ws[c] = avg
                else:
                    del ws[c]
        self.weights = {f: ws for f, ws in self.weights.items() if ws}


def tag(tagger, words):
    tags, prev, prev2 = [], "<s>", "<s>"
    for i in range(len(words)):
        t = tagger.predict(token_features(words, i, prev, prev2))
        tags.append(t)
        prev2, prev = prev, t
    return tags


def train(data, epochs=8, seed=2):
    rng = random.Random(seed)
    tagger = Perceptron(TAGS)
    kinds = Perceptron(sorted({k for _, _, k in data if k is not None}))
    data = list(data)
    for _ in range(epochs):
        rng.shuffle(data)
        for words, gold, kind in data:
            prev, prev2 = "<s>", "<s>"
            for i in range(len(words)):
                features = token_features(words, i, prev, prev2)
                guess = tagger.predict(features)
                if gold[i] is not None:
                    tagger.update(gold[i], guess, features)
                prev2, prev = prev, guess
            if kind is not None:
                features = message_features(words)
                kinds.update(kind, kinds.predict(features), features)
    tagger.average()
    kinds.average()
    return tagger, kinds


# ---------------------------------------------------------------- scoring

def spans(tags):
    out, start = set(), None
    for i, t in enumerate(tags + ["O"]):
        if start is not None and (i == len(tags) or t != tags[start]):
            out.add((tags[start], start, i))
            start = None
        if start is None and i < len(tags) and t != "O":
            start = i
    return out


def score(tagger, kinds, tests):
    """tests: (words, tags, kind, weight). Field precision/recall/F1 and kind accuracy, weighted by real message counts."""
    tp, fp, fn = collections.Counter(), collections.Counter(), collections.Counter()
    right = total = 0.0
    for words, gold, kind, weight in tests:
        g, p = spans(gold), spans(tag(tagger, words))
        for field, *_ in p & g:
            tp[field] += weight
        for field, *_ in p - g:
            fp[field] += weight
        for field, *_ in g - p:
            fn[field] += weight
        right += weight * (kinds.predict(message_features(words)) == kind)
        total += weight
    fields = {}
    for f in TAGS[1:]:
        precision = tp[f] / (tp[f] + fp[f]) if tp[f] + fp[f] else 1.0
        recall = tp[f] / (tp[f] + fn[f]) if tp[f] + fn[f] else 1.0
        fields[f] = (precision, recall, 2 * precision * recall / (precision + recall) if precision + recall else 0.0, tp[f] + fn[f])
    return fields, right / total if total else 1.0


def per_template(t):
    return min(80, 12 + int(6 * math.sqrt(t["messages"])))


# Our institution ids → finndot's bank names, to also hold out the same bank's public examples (--strict)
SAME_BANK = {"hdfc_bank": "hdfc", "idfc_first": "idfc", "bobcard": "bob", "hsbc": "hsbc", "icici_bank": "icici",
             "indian_bank": "indianbank", "axis_bank": "axis", "airtel_payments_bank": "airtel", "sbi": "sbi", "utkarsh_bank": "utkarsh"}


def held_out(args):
    bank, templates, extra, strict = args
    rng = random.Random(hash(bank) & 0xFFFF)
    train_set = samples([t for t in templates if t["institution"] != bank], rng, per_template)
    same = SAME_BANK.get(bank, bank)
    train_set += [(w, g, k) for w, g, k, b in extra if not (strict and b.lower().replace(" ", "").startswith(same))]
    tagger, kinds = train(train_set)
    tests = []
    for t in templates:
        if t["institution"] == bank:
            tests += [(*render(t, rng), t["messages"] / 5) for _ in range(5)]
    return bank, sum(t["messages"] for t in templates if t["institution"] == bank), score(tagger, kinds, tests)


def evaluate(templates, extra=(), strict=False):
    banks = sorted({t["institution"] for t in templates}, key=lambda b: -sum(t["messages"] for t in templates if t["institution"] == b))
    with multiprocessing.Pool() as pool:
        results = pool.map(held_out, [(b, templates, extra, strict) for b in banks])
    combined = collections.defaultdict(lambda: [0.0, 0.0])
    print(f"{'held-out bank':22}{'msgs':>6}  kind   " + "  ".join(f"{f:>8}" for f in TAGS[1:]) + "   (F1 on the bank's messages)")
    for bank, messages, (fields, kind_acc) in results:
        print(f"{bank:22}{messages:6}  {kind_acc:5.0%}  " + "  ".join(f"{fields[f][2]:8.0%}" if fields[f][3] else f"{'-':>8}" for f in TAGS[1:]))
        combined["kind"][0] += kind_acc * messages
        combined["kind"][1] += messages
        for f in TAGS[1:]:
            if fields[f][3]:
                combined[f][0] += fields[f][2] * fields[f][3]
                combined[f][1] += fields[f][3]
    print(f"{'all (weighted)':22}{int(combined['kind'][1]):6}  {combined['kind'][0] / combined['kind'][1]:5.0%}  "
          + "  ".join(f"{combined[f][0] / combined[f][1]:8.0%}" for f in TAGS[1:]))


def save(tagger, kinds, path):
    model = {"version": 1, "token": TOKEN.pattern, "tags": tagger.classes, "kinds": kinds.classes,
             "tagger": tagger.weights, "classifier": kinds.weights}
    with open(path, "w") as f:
        json.dump(model, f, separators=(",", ":"))


def cross_phone(train_paths, test_path, extra):
    """Train on other phones' templates (plus public data), test on a phone the model never saw; three seeds."""
    train_templates = [t for p in train_paths for t in prepared(json.load(open(p))["templates"])]
    test_templates = prepared(json.load(open(test_path))["templates"])
    runs = []
    for seed in (1, 2, 3):
        rng = random.Random(seed)
        tagger, kinds = train(samples(train_templates, rng, per_template) + [(w, g, k) for w, g, k, _ in extra], seed=seed)
        tests = [(*render(t, random.Random(100 + seed + i)), t["messages"] / 5) for i, t in enumerate(test_templates) for _ in range(5)]
        runs.append(score(tagger, kinds, tests))
    print(f"  {'kind':9}" + "".join(f"{r[1]:7.0%}" for r in runs))
    for f in TAGS[1:]:
        if runs[0][0][f][3]:
            print(f"  {f:9}" + "".join(f"{r[0][f][2]:7.0%}" for r in runs))


if __name__ == "__main__":
    command, path = sys.argv[1], sys.argv[2]
    templates = prepared(json.load(open(path))["templates"]) if command != "cross-phone" else []
    extra = []
    if "--extra" in sys.argv:
        extra = load_finndot(sys.argv[sys.argv.index("--extra") + 1])
        print(f"extra: {len(extra)} public synthetic messages", file=sys.stderr)
    if command == "evaluate":
        evaluate(templates, extra, strict="--strict" in sys.argv)
    elif command == "cross-phone":  # cross-phone train1.json,train2.json test.json [--extra finndot.jsonl]
        cross_phone(path.split(","), sys.argv[3], extra)
    elif command == "train":
        tagger, kinds = train(samples(templates, random.Random(7), per_template) + [(w, g, k) for w, g, k, _ in extra])
        save(tagger, kinds, sys.argv[3])
    elif command == "show":
        rng = random.Random(3)
        for t in templates[: int(sys.argv[3]) if len(sys.argv) > 3 else 5]:
            words, tags, kind = render(t, rng)
            print(kind, "|", " ".join(w if g == "O" else f"[{w}]{g[:3]}" for w, g in zip(words, tags)))
