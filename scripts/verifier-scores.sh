#!/usr/bin/env sh
set -eu

project=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT HUP INT TERM
source_dir="$project/app/src/main/java/io/github/sygix/flechettes"

javac -encoding UTF-8 -d "$work" "$source_dir/Match.java" "$source_dir/ScoreInput.java" \
    "$source_dir/VoiceCommand.java" "$source_dir/ScoreSpeech.java" "$source_dir/NaturalVoice.java" \
    "$source_dir/Checkout.java" "$source_dir/VoiceInterpretation.java" \
    "$source_dir/BoardScan.java" "$source_dir/PlayerStats.java" \
    "$source_dir/SpeechSegmenter.java" "$project/scripts/ScoreChecks.java"
java -cp "$work" io.github.sygix.flechettes.ScoreChecks
