#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
java scripts/ParseJava.java src
javac -d "$work" src/main/java/ru/tattoobook/Rules.java scripts/RulesSmoke.java
java -cp "$work" ru.tattoobook.RulesSmoke
node --check src/main/resources/static/app.js
printf 'JS syntax: OK\n'
