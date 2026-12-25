#!/bin/bash
# Fetches the fonts a book can be read in: they are too big to keep in the repository.
set -e
cd "$(dirname "$0")/../app/src/main"; mkdir -p assets/fonts; cd assets/fonts
get() { [ -s "$1" ] || curl -fsSL --retry 3 -o "$1" "$2"; }
get Amiri.ttf https://github.com/google/fonts/raw/main/ofl/amiri/Amiri-Regular.ttf
get Scheherazade.ttf https://github.com/google/fonts/raw/main/ofl/scheherazadenew/ScheherazadeNew-Regular.ttf
get Literata.ttf "https://github.com/google/fonts/raw/main/ofl/literata/Literata%5Bopsz,wght%5D.ttf"
cp -n ../../res/font/vazirmatn.ttf Vazirmatn.ttf || true
ls -la
