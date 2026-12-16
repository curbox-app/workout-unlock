#!/usr/bin/env bash
# Sets up release signing on GitHub and pushes this project, which starts a release.
#
# The first time, it asks for your keystore, its password and the key to sign with, checks
# them on this machine, and stores them as encrypted GitHub Actions secrets. Then it commits
# (after asking) and pushes. The release workflow (.github/workflows/release.yml) builds a
# signed APK for every push to main and publishes it as a GitHub release.
#
# After that, running it again just commits and pushes. Passwords are never written to disk,
# passed on a command line, or echoed. Needs git, the GitHub CLI (gh) and a JDK.

set -euo pipefail

REPO="curbox-app/workout-unlock"
BRANCH="main"
WORKFLOW="release.yml"
SECRETS="SIGNING_KEYSTORE_BASE64 SIGNING_STORE_PASSWORD SIGNING_KEY_ALIAS SIGNING_KEY_PASSWORD"
# GitHub secrets hold at most 48 KB, and base64 grows a file by a third.
MAX_KEYSTORE_BYTES=36000

KEYSTORE=""
UPDATE_SIGNING=0
DRY_RUN=0

usage() {
    cat <<EOF
Usage: scripts/release.sh [options] [KEYSTORE]

Pushes this project to github.com/$REPO, setting up release signing first if needed.

Options:
  --keystore FILE    Keystore to sign releases with (.jks or .p12). Implies --update-signing.
  --update-signing   Ask for the signing details again and replace the GitHub secrets.
  --repo OWNER/NAME  Push somewhere else (default: $REPO).
  --dry-run          Check everything, but don't set secrets, commit or push.
  -h, --help         Show this help.
EOF
}

if [ -t 2 ]; then B=$'\033[1m' Y=$'\033[33m' R=$'\033[31m' G=$'\033[32m' N=$'\033[0m'; else B="" Y="" R="" G="" N=""; fi
step() { printf '\n%s==> %s%s\n' "$B" "$*" "$N" >&2; }
info() { printf '%s\n' "$*" >&2; }
ok() { printf '%s%s%s\n' "$G" "$*" "$N" >&2; }
warn() { printf '%s%s%s\n' "$Y" "$*" "$N" >&2; }
die() { printf '%sError: %s%s\n' "$R" "$*" "$N" >&2; exit 1; }

# ask VAR "Question" [default]
ask() {
    local __reply __prompt=$2
    [ -n "${3-}" ] && __prompt="$__prompt [$3]"
    read -r -p "$__prompt: " __reply || die "No answer given."
    [ -n "$__reply" ] || __reply=${3-}
    printf -v "$1" '%s' "$__reply"
}

# ask_secret VAR "Question": reads without echoing.
ask_secret() {
    local __reply
    read -r -s -p "$2: " __reply || die "No answer given."
    printf '\n' >&2
    printf -v "$1" '%s' "$__reply"
}

confirm() {
    local reply
    read -r -p "$1 [y/N] " reply || return 1
    case $reply in [yY] | [yY][eE][sS]) return 0 ;; *) return 1 ;; esac
}

# Runs a command, or only prints it in a dry run.
run() {
    if [ "$DRY_RUN" = 1 ]; then info "[dry run] $*"; else "$@"; fi
}

while [ $# -gt 0 ]; do
    case $1 in
        --keystore) KEYSTORE=${2-}; UPDATE_SIGNING=1; shift 2 || die "--keystore needs a file." ;;
        --update-signing) UPDATE_SIGNING=1; shift ;;
        --repo) REPO=${2-}; shift 2 || die "--repo needs OWNER/NAME." ;;
        --dry-run) DRY_RUN=1; shift ;;
        -h | --help) usage; exit 0 ;;
        -*) usage >&2; die "Unknown option: $1" ;;
        *) KEYSTORE=$1; UPDATE_SIGNING=1; shift ;;
    esac
done

cd "$(dirname "$0")/.."
[ -f settings.gradle.kts ] || die "Can't find the project next to this script."

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

# --- Checks ------------------------------------------------------------------------------

step "Checking GitHub"
command -v git > /dev/null || die "git isn't installed."
command -v gh > /dev/null || die "The GitHub CLI isn't installed. Get it from https://cli.github.com"
gh auth status > /dev/null 2>&1 || die "You're not logged in to GitHub. Run: gh auth login"
scopes=$(gh auth status 2>&1 | grep -i 'token scopes' || true)
if [ -n "$scopes" ] && [[ $scopes != *workflow* ]]; then
    die "Your GitHub login can't push workflow files. Run: gh auth refresh -h github.com -s workflow"
fi

if ! permission=$(gh repo view "$REPO" --json viewerPermission --jq .viewerPermission 2> /dev/null); then
    warn "github.com/$REPO doesn't exist, or you can't see it."
    confirm "Create it?" || die "Nothing to push to."
    ask visibility "Public or private" "public"
    case $visibility in public | private) ;; *) die "Answer public or private." ;; esac
    run gh repo create "$REPO" "--$visibility" --description "Unlock Curbox by working out on camera"
    permission=ADMIN
fi
[ "$permission" = ADMIN ] || die "Setting secrets on $REPO needs admin access; you have ${permission:-none}."
ok "Pushing to github.com/$REPO"

# --- Signing -----------------------------------------------------------------------------

find_java() {
    local studio="/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java"
    if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
        JAVA="$JAVA_HOME/bin/java"
    elif command -v java > /dev/null && java -version > /dev/null 2>&1; then
        JAVA=java
    elif [ -x "$studio" ]; then
        JAVA=$studio
    else
        die "Java wasn't found. Install a JDK or set JAVA_HOME."
    fi
}

# Opens the keystore the same way the Android build does, so a password that passes here also
# works for signing. Passwords arrive in the environment, not as arguments.
write_checker() {
    cat > "$WORK/KeystoreCheck.java" <<'JAVA'
import java.io.File;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.X509Certificate;
import java.util.Collections;

public class KeystoreCheck {
    public static void main(String[] args) throws Exception {
        char[] storePass = System.getenv("KS_PASS").toCharArray();
        KeyStore store;
        try {
            store = KeyStore.getInstance(new File(args[0]), storePass);
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        if (args.length == 1) {
            for (String alias : Collections.list(store.aliases())) {
                if (store.isKeyEntry(alias)) System.out.println("alias " + alias);
            }
            return;
        }
        String keyPass = System.getenv("K_PASS");
        try {
            Key key = store.getKey(args[1], keyPass == null ? storePass : keyPass.toCharArray());
            if (!(key instanceof PrivateKey)) System.exit(3);
        } catch (UnrecoverableKeyException e) {
            System.exit(3);
        }
        X509Certificate cert = (X509Certificate) store.getCertificate(args[1]);
        StringBuilder sha = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())) {
            sha.append(String.format("%02x", b)); // same format as the release notes
        }
        System.out.println("owner " + cert.getSubjectX500Principal().getName());
        System.out.println("expires " + cert.getNotAfter());
        System.out.println("sha256 " + sha);
    }
}
JAVA
}

setup_signing() {
    step "Release signing"
    find_java
    write_checker

    [ -n "$KEYSTORE" ] || ask KEYSTORE "Keystore file (.jks or .p12)"
    KEYSTORE=${KEYSTORE/#\~/$HOME}
    [ -f "$KEYSTORE" ] || die "There's no file at $KEYSTORE"
    local size
    size=$(wc -c < "$KEYSTORE" | tr -d ' ')
    [ "$size" -le "$MAX_KEYSTORE_BYTES" ] || die "That file is $size bytes, too big for a GitHub secret. Is it really a keystore?"

    local listing="" tries=0
    while :; do
        ask_secret STORE_PASS "Keystore password"
        if listing=$(KS_PASS=$STORE_PASS "$JAVA" "$WORK/KeystoreCheck.java" "$KEYSTORE" 2>&1); then
            break
        fi
        tries=$((tries + 1))
        [ "$tries" -lt 3 ] || die "Couldn't open the keystore: $listing"
        warn "That didn't open the keystore: $listing"
    done

    local aliases count
    aliases=$(printf '%s\n' "$listing" | sed -n 's/^alias //p')
    count=$(printf '%s' "$aliases" | grep -c . || true)
    if [ "$count" = 0 ]; then
        die "This keystore has no private keys, so it can't sign anything."
    elif [ "$count" = 1 ]; then
        KEY_ALIAS=$aliases
        info "Signing key: $KEY_ALIAS"
    else
        info "This keystore has $count keys:"
        printf '%s\n' "$aliases" | sed 's/^/  /' >&2
        ask KEY_ALIAS "Key alias to sign with" "$(printf '%s\n' "$aliases" | head -1)"
        printf '%s\n' "$aliases" | grep -qxF -- "$KEY_ALIAS" || die "There's no key called '$KEY_ALIAS' in this keystore."
    fi

    # Most keys share the keystore password. Only ask for a key password if that doesn't work.
    local details
    KEY_PASS=$STORE_PASS
    tries=0
    until details=$(KS_PASS=$STORE_PASS K_PASS=$KEY_PASS "$JAVA" "$WORK/KeystoreCheck.java" "$KEYSTORE" "$KEY_ALIAS" 2> /dev/null); do
        [ "$tries" = 0 ] || warn "That password doesn't unlock key '$KEY_ALIAS'."
        tries=$((tries + 1))
        [ "$tries" -le 3 ] || die "Couldn't unlock key '$KEY_ALIAS'."
        ask_secret KEY_PASS "Password for key '$KEY_ALIAS'"
    done

    ok "The passwords work."
    info ""
    info "  Certificate: $(printf '%s\n' "$details" | sed -n 's/^owner //p')"
    info "  Expires:     $(printf '%s\n' "$details" | sed -n 's/^expires //p')"
    info "  SHA-256:     $(printf '%s\n' "$details" | sed -n 's/^sha256 //p')"
    info ""
    info "Android only installs an update if it's signed with the same key as the version"
    info "already installed, so every future release has to use this key."
    confirm "Sign releases with this key?" || die "Stopped. Nothing was uploaded."

    step "Saving signing secrets on $REPO"
    if [ "$DRY_RUN" = 1 ]; then
        info "[dry run] would set $SECRETS"
    else
        base64 < "$KEYSTORE" | tr -d '\n' | gh secret set SIGNING_KEYSTORE_BASE64 --repo "$REPO"
        printf '%s' "$STORE_PASS" | gh secret set SIGNING_STORE_PASSWORD --repo "$REPO"
        printf '%s' "$KEY_ALIAS" | gh secret set SIGNING_KEY_ALIAS --repo "$REPO"
        printf '%s' "$KEY_PASS" | gh secret set SIGNING_KEY_PASSWORD --repo "$REPO"
    fi
    STORE_PASS="" KEY_PASS=""
}

existing=$(gh secret list --repo "$REPO" --json name --jq '.[].name' 2> /dev/null || true)
missing=""
for name in $SECRETS; do
    printf '%s\n' "$existing" | grep -qx "$name" || missing="$missing $name"
done
if [ "$UPDATE_SIGNING" = 1 ] || [ -n "$missing" ]; then
    setup_signing
else
    step "Release signing"
    ok "Signing secrets are already set on $REPO. Use --update-signing to replace them."
fi

# --- Commit and push ---------------------------------------------------------------------

step "Preparing the push"
if [ ! -d .git ]; then
    run git init -q -b "$BRANCH"
fi

url="https://github.com/$REPO.git"
origin=$(git remote get-url origin 2> /dev/null || true)
if [ -z "$origin" ]; then
    run git remote add origin "$url"
elif [ "$origin" != "$url" ] && [ "$origin" != "${url%.git}" ] && [ "$origin" != "git@github.com:$REPO.git" ]; then
    confirm "The remote 'origin' points to $origin. Point it to $url?" || die "Stopped before pushing."
    run git remote set-url origin "$url"
fi

if [ -n "$(git status --porcelain 2> /dev/null)" ]; then
    info "Uncommitted changes:"
    git status --short >&2
    if confirm "Commit all of these?"; then
        ask message "Commit message" "Update"
        run git add -A
        # Last line of defence against publishing a signing key or machine-specific file.
        risky=$(git diff --cached --name-only | grep -Ei '\.(jks|keystore|p12|pfx|pem)$|(^|/)local\.properties$' || true)
        if [ -n "$risky" ]; then
            git reset -q
            die "Refusing to commit files that look private: $risky"
        fi
        run git commit -q -m "$message"
    else
        warn "Leaving them out. Only committed work is pushed."
    fi
fi

git rev-parse -q --verify HEAD > /dev/null 2>&1 || [ "$DRY_RUN" = 1 ] || die "There are no commits to push yet."
branch=$(git symbolic-ref --short HEAD 2> /dev/null || echo "$BRANCH")
[ "$branch" = "$BRANCH" ] || warn "You're on '$branch'. Only pushes to '$BRANCH' are released."

step "Pushing $branch"
# Use the GitHub CLI's login for this push only, without changing your git config.
if ! run git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push -u origin "$branch"; then
    die "The push failed. If $REPO already has commits you don't, run: git pull --rebase origin $branch"
fi

if [ "$DRY_RUN" = 1 ]; then
    ok "Dry run finished. Nothing was uploaded, committed or pushed."
    exit 0
fi
if [ "$branch" != "$BRANCH" ]; then
    ok "Pushed. No release, since this isn't $BRANCH."
    exit 0
fi

ok "Pushed. GitHub is building the release: https://github.com/$REPO/actions"
if confirm "Follow the build here?"; then
    sha=$(git rev-parse HEAD)
    run_id=""
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
        run_id=$(gh run list --repo "$REPO" --workflow "$WORKFLOW" --commit "$sha" --json databaseId --jq '.[0].databaseId // empty' 2> /dev/null || true)
        [ -n "$run_id" ] && break
        sleep 2
    done
    [ -n "$run_id" ] || die "The build hasn't shown up yet. Check https://github.com/$REPO/actions"
    if gh run watch "$run_id" --repo "$REPO" --exit-status; then
        ok "Released: https://github.com/$REPO/releases/latest"
    else
        die "The release build failed. Logs: https://github.com/$REPO/actions/runs/$run_id"
    fi
fi
