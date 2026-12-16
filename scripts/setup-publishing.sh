#!/bin/bash
# Puts a fresh Maven Central login and a fresh signing key where Gradle reads
# them, outside every repository: ~/.gradle. Run it yourself, in a terminal.
# What you type is not shown, and nothing secret is printed or written here.
set -euo pipefail
umask 077

props="$HOME/.gradle/gradle.properties"
ring="$HOME/.gradle/maven-signing.gpg"

command -v gpg >/dev/null || { echo "This needs gpg. Install it with: brew install gnupg"; exit 1; }
[ ! -e "$ring" ] || { echo "$ring is already there. Move it away first to make a new key."; exit 1; }

echo "Make a token at https://central.sonatype.com/usertoken and paste its two halves."
read -rsp "Token username: " login; echo
read -rsp "Token password: " secret; echo
echo "The signing key's public half carries a name and an email that anyone can see."
read -rp "Name: " name
read -rp "Email: " email
[ -n "$login" ] && [ -n "$secret" ] && [ -n "$name" ] && [ -n "$email" ] || { echo "All four are needed."; exit 1; }

# No one has to remember this one: Gradle reads it from the file below.
phrase=$(openssl rand -hex 24)
print=$(gpg --batch --status-fd 1 --pinentry-mode loopback --passphrase-fd 3 \
    --quick-generate-key "$name <$email>" rsa4096 sign never 3<<<"$phrase" | awk '/KEY_CREATED/ { print $4 }')
[ -n "$print" ] || { echo "gpg did not make a key."; exit 1; }
gpg --batch --pinentry-mode loopback --passphrase-fd 3 --output "$ring" --export-secret-keys "$print" 3<<<"$phrase"

mkdir -p "$HOME/.gradle"
touch "$props"
next=$(mktemp "$HOME/.gradle/properties.XXXXXX")
grep -vE '^[[:space:]]*(mavenCentral(Username|Password)|signing\.(keyId|password|secretKeyRingFile))[[:space:]]*=' "$props" > "$next" || true
{
    echo
    echo "mavenCentralUsername=${login//\\/\\\\}"
    echo "mavenCentralPassword=${secret//\\/\\\\}"
    echo "signing.keyId=${print: -8}"
    echo "signing.password=$phrase"
    echo "signing.secretKeyRingFile=$ring"
} >> "$next"
mv "$next" "$props"

# Central checks signatures against a public key server.
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys "$print" ||
    echo "The public key did not go out. Try again with: gpg --keyserver hkps://keyserver.ubuntu.com --send-keys $print"

echo "Done. The new key is $print."
