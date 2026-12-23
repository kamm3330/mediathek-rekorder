#!/usr/bin/env python3
"""Erzeugt assets/woerter.bin für das Spiel Scrabble aus https://github.com/enz/german-wordlist (CC0).
Aufruf: mkwords.py words. Format je Wort: (gemeinsamer Anfang mit dem vorigen | Restlänge<<4), Rest als Buchstaben-Nummern 0..28."""
import os, sys
AB = "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜ"
words = set()
for l in open(sys.argv[1], encoding="utf8"):
    w = l.strip().replace("ß", "ss").upper()
    if 2 <= len(w) <= 15 and all(c in AB for c in w):
        words.add(bytes(AB.index(c) for c in w))
out, prev = bytearray(), b""
for w in sorted(words):
    n = 0
    while n < min(len(w), len(prev)) and w[n] == prev[n]: n += 1
    out.append(n | (len(w) - n) << 4); out += w[n:]; prev = w
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "woerter.bin"), "wb").write(out)
print(len(words), "Wörter,", len(out), "Bytes")
