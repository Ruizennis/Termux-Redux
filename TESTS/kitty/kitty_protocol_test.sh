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
    exec 3<>"$TTY"
    old_stty=$(stty -g <&3)
    stty raw -echo min 0 time 2 <&3
    while IFS= read -r -t 0.02 -n 256 _ <&3; do :; done
    printf '%s' "$seq" >&3
    if IFS= read -r -t "$timeout" -d '\' reply <&3; then
        reply+='\'
    fi
    stty "$old_stty" <&3
    exec 3>&-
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

RGBA_HEX=""
RGB_HEX=""
for ((i=0; i<32; i++)); do
    RGBA_HEX+='\x00\xc8\x78\xff'
    RGB_HEX+='\xff\x40\x20'
done
B64_RGBA=$(printf '%b' "$RGBA_HEX" | base64 | tr -d '\n')
B64_RGB=$(printf '%b' "$RGB_HEX" | base64 | tr -d '\n')

C1="${B64_RGBA:0:37}"
C2="${B64_RGBA:37:53}"
C3="${B64_RGBA:90}"

printf '%s' "${ESC}_Ga=d,d=a${ST}" > "$TTY"

check "1. a=q query (f=32)"            "${ESC}_Gq=0,a=q,i=1,s=8,v=4;${B64_RGBA}${ST}"
check "2. single U=1 a=T (f=32)"       "${ESC}_Gq=0,a=T,U=1,i=10,s=8,v=4,c=4,r=2;${B64_RGBA}${ST}"
check "3. f=24 RGB_565 U=1 a=T"        "${ESC}_Gq=0,a=T,U=1,i=11,f=24,s=8,v=4,c=4,r=2;${B64_RGB}${ST}"
check "4. uneven m=1/m=0 chunking"     "${ESC}_Gq=0,a=T,U=1,i=12,s=8,v=4,c=4,r=2,m=1;${C1}${ST}${ESC}_Gm=1;${C2}${ST}${ESC}_Gm=0;${C3}${ST}"
check "5. overwrite i=10"              "${ESC}_Gq=0,a=T,U=1,i=10,s=8,v=4,c=4,r=2;${B64_RGBA}${ST}"

check "6a. a=t i=70"                   "${ESC}_Gq=0,a=t,i=70,s=8,v=4;${B64_RGBA}${ST}"
check "6b. a=p U=1 i=70"               "${ESC}_Gq=0,a=p,U=1,i=70,c=4,r=2;${ST}"
printf '%s' "${ESC}_Ga=d,d=I,i=70${ST}" > "$TTY"
check "6c. a=p after d=I -> ENOENT"    "${ESC}_Gq=0,a=p,U=1,i=70,c=4,r=2;${ST}" "ENOENT"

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

BAD_ETC=$(printf '/etc/hosts' | base64 | tr -d '\n')
BAD_OTHER=$(printf '/data/data/com.android.settings/shared_prefs/a.xml' | base64 | tr -d '\n')
check "8. t=f /etc/hosts rejected"       "${ESC}_Gq=0,a=T,t=f,f=100,i=97;${BAD_ETC}${ST}" "EINVAL"
check "9. t=f other-app rejected"        "${ESC}_Gq=0,a=T,t=f,f=100,i=98;${BAD_OTHER}${ST}" "EINVAL"
check "10. zero dims s=0,v=0 -> EINVAL"  "${ESC}_Gq=0,a=T,i=99,s=0,v=0;${B64_RGBA}${ST}" "EINVAL"

if [[ -f "$HOME/image.jpeg" ]]; then
    B64_PATH=$(printf '%s' "$HOME/image.jpeg" | base64 | tr -d '\n')
    check "11. t=f ~/image.jpeg U=1" "${ESC}_Gq=0,a=T,t=f,f=100,U=1,i=80,c=20,r=10;${B64_PATH}${ST}" "OK" 3
fi

check "12. x/y/w/h crop + clamp"         "${ESC}_Gq=0,a=T,U=1,i=200,s=8,v=4,x=2,y=1,w=99,h=99;${B64_RGBA}${ST}"
check "13. X=/Y= sub-cell offset"        "${ESC}_Gq=0,a=T,U=1,i=201,s=8,v=4,X=3,Y=2;${B64_RGBA}${ST}"
check "14a. a=t i=210 for p= slots"      "${ESC}_Gq=0,a=t,i=210,s=8,v=4;${B64_RGBA}${ST}"
check "14b. a=p i=210 p=1 z=5"           "${ESC}_Gq=0,a=p,U=1,i=210,p=1,z=5,c=4,r=2;${ST}"
check "14c. a=p i=210 p=2 z=7"           "${ESC}_Gq=0,a=p,U=1,i=210,p=2,z=7,c=4,r=2;${ST}"
printf '%s' "${ESC}_Ga=d,d=i,i=210,p=1${ST}" > "$TTY"
printf '%s' "${ESC}_Ga=d,d=z,z=7${ST}" > "$TTY"
printf '%s' "${ESC}_Ga=d,d=x,x=1${ST}${ESC}_Ga=d,d=y,y=1${ST}" > "$TTY"
check "15a. a=t i=220 for d=R"           "${ESC}_Gq=0,a=t,i=220,s=8,v=4;${B64_RGBA}${ST}"
check "15b. a=p i=220 before d=R"        "${ESC}_Gq=0,a=p,U=1,i=220,c=4,r=2;${ST}"
printf '%s' "${ESC}_Ga=d,d=R,x=219,y=221${ST}" > "$TTY"
check "15c. a=p after d=R -> ENOENT"     "${ESC}_Gq=0,a=p,U=1,i=220,c=4,r=2;${ST}" "ENOENT"

printf '%s' "${ESC}_Ga=d,d=a${ST}" > "$TTY"
printf '\nSUMMARY: %d passed, %d failed\n' "$PASS" "$FAIL"
(( FAIL == 0 ))
