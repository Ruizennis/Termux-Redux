#!/usr/bin/env bash
set -u

ESC=$'\033'
ST=$'\033\\'
PASS=0
FAIL=0
TTY="/dev/tty"

send_and_read() {
    local seq="$1"
    local timeout="${2:-1}"
    local old_stty reply=""
    old_stty=$(stty -g < "$TTY")
    stty raw -echo min 0 time 1 < "$TTY"
    printf '%b' "$seq" > "$TTY"
    local start end now ch
    start=$(date +%s%3N 2>/dev/null || echo 0)
    end=$(( start + timeout * 1000 ))
    while true; do
        if IFS= read -r -t 0.15 -N 256 ch < "$TTY"; then
            reply+="$ch"
            [[ "$reply" == *"_G"*"\\"* ]] && break
        fi
        now=$(date +%s%3N 2>/dev/null || echo "$end")
        (( now >= end )) && break
    done
    stty "$old_stty" < "$TTY"
    REPLY_STR="$reply"
}

check() {
    local name="$1" seq="$2" want="${3:-OK}" timeout="${4:-2}"
    send_and_read "$seq" "$timeout"
    local clean="${REPLY_STR//$ESC/ESC}"
    if [[ "$REPLY_STR" == *"$want"* ]]; then
        printf '[PASS] %s -> %s\n' "$name" "${clean:-'(no reply)'}"
        PASS=$((PASS + 1))
    else
        printf '[FAIL] %s -> %s (wanted %s)\n' "$name" "${clean:-'(no reply)'}" "$want"
        FAIL=$((FAIL + 1))
    fi
}

# Build tiny 8x4 RGBA (f=32, 128 bytes) and 8x4 RGB (f=24, 96 bytes) payloads in pure bash
RGBA_HEX=""
RGB_HEX=""
for ((i=0; i<32; i++)); do
    RGBA_HEX+='\x00\xc8\x78\xff'
    RGB_HEX+='\xff\x40\x20'
done
B64_RGBA=$(printf '%b' "$RGBA_HEX" | base64 | tr -d '\n')
B64_RGB=$(printf '%b' "$RGB_HEX" | base64 | tr -d '\n')

# Split B64_RGBA into 3 uneven chunks (tests streaming carry buffer!)
C1="${B64_RGBA:0:37}"
C2="${B64_RGBA:37:53}"
C3="${B64_RGBA:90}"

# Reset
printf '%b' "${ESC}_Ga=d,d=a${ST}" > "$TTY"

check "1. a=q query (f=32)"          "${ESC}_Gq=0,a=q,i=1,s=8,v=4;${B64_RGBA}${ST}"
check "2. single U=1 a=T (f=32)"     "${ESC}_Gq=0,a=T,U=1,i=10,s=8,v=4,c=4,r=2;${B64_RGBA}${ST}"
check "3. f=24 RGB_565 U=1 a=T"      "${ESC}_Gq=0,a=T,U=1,i=11,f=24,s=8,v=4,c=4,r=2;${B64_RGB}${ST}"
check "4. uneven m=1/m=0 chunking"   "${ESC}_Gq=0,a=T,U=1,i=12,s=8,v=4,c=4,r=2,m=1;${C1}${ST}${ESC}_Gm=1;${C2}${ST}${ESC}_Gm=0;${C3}${ST}"
check "5. overwrite i=10"            "${ESC}_Gq=0,a=T,U=1,i=10,s=8,v=4,c=4,r=2;${B64_RGBA}${ST}"

# Transmit -> place -> delete I -> ENOENT
check "6a. a=t i=70"                 "${ESC}_Gq=0,a=t,i=70,s=8,v=4;${B64_RGBA}${ST}"
check "6b. a=p U=1 i=70"             "${ESC}_Gq=0,a=p,U=1,i=70,c=4,r=2;${ST}"
printf '%b' "${ESC}_Ga=d,d=I,i=70${ST}" > "$TTY"
check "6c. a=p after d=I -> ENOENT"  "${ESC}_Gq=0,a=p,U=1,i=70,c=4,r=2;${ST}" "ENOENT"

# Rapid 20x d=i + uneven chunked U=1 toggle
OK20=0
for ((n=0; n<20; n++)); do
    send_and_read "${ESC}_Ga=d,d=i,i=36232${ST}${ESC}_Gq=0,a=T,U=1,i=36232,s=8,v=4,c=8,r=4,m=1;${C1}${ST}${ESC}_Gm=1;${C2}${ST}${ESC}_Gm=0;${C3}${ST}" 1
    [[ "$REPLY_STR" == *"OK"* ]] && OK20=$((OK20 + 1))
done
if (( OK20 == 20 )); then
    printf '[PASS] 7. 20x rapid d=i + uneven chunked U=1 -> %d/20 OK\n' "$OK20"
    PASS=$((PASS + 1))
else
    printf '[FAIL] 7. 20x rapid d=i + uneven chunked U=1 -> %d/20 OK\n' "$OK20"
    FAIL=$((FAIL + 1))
fi

# Security & bad-input checks
BAD_ETC=$(printf '/etc/hosts' | base64 | tr -d '\n')
BAD_OTHER=$(printf '/data/data/com.android.settings/shared_prefs/a.xml' | base64 | tr -d '\n')
check "8. t=f /etc/hosts rejected"     "${ESC}_Gq=0,a=T,t=f,f=100,i=97;${BAD_ETC}${ST}" "EINVAL"
check "9. t=f other-app rejected"      "${ESC}_Gq=0,a=T,t=f,f=100,i=98;${BAD_OTHER}${ST}" "EINVAL"
check "10. zero dims s=0,v=0 -> EINVAL" "${ESC}_Gq=0,a=T,i=99,s=0,v=0;${B64_RGBA}${ST}" "EINVAL"

# Optional valid image.jpeg check if present in ~
if [[ -f "$HOME/image.jpeg" ]]; then
    B64_PATH=$(printf '%s' "$HOME/image.jpeg" | base64 | tr -d '\n')
    check "11. t=f ~/image.jpeg U=1" "${ESC}_Gq=0,a=T,t=f,f=100,U=1,i=80,c=20,r=10;${B64_PATH}${ST}" "OK" 3
fi

printf '%b' "${ESC}_Ga=d,d=a${ST}" > "$TTY"
printf '\nSUMMARY: %d passed, %d failed\n' "$PASS" "$FAIL"
(( FAIL == 0 ))
