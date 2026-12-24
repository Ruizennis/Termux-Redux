#!/usr/bin/env bash
set -u

ESC=$'\033'
ST=$'\033\\'

# Solid green 8x4 RGBA (f=32) and solid orange 8x4 RGB (f=24, RGB_565)
RGBA_HEX=""
RGB_HEX=""
for ((i=0; i<32; i++)); do
    RGBA_HEX+='\x00\xdc\x64\xff'
    RGB_HEX+='\xff\x80\x00'
done
B64_RGBA=$(printf '%b' "$RGBA_HEX" | base64 | tr -d '\n')
B64_RGB=$(printf '%b' "$RGB_HEX" | base64 | tr -d '\n')

printf '%b' "${ESC}_Ga=d,d=a${ST}${ESC}[2J${ESC}[H"
printf '%b' "${ESC}[1;1HTOP-LEFT MUST BE CLEAN"

# Virtual U=1 green box (f=32, id=12) at row 3, col 5
printf '%b' "${ESC}_Gq=2,a=T,U=1,i=12,s=8,v=4,c=10,r=4;${B64_RGBA}${ST}"
for ((r=0; r<4; r++)); do
    printf '%b' "${ESC}[$((r+3));5H${ESC}[38;2;0;0;12m"
    for ((c=0; c<10; c++)); do printf '\U0010EEEE\u0305'; done
    printf '%b' "${ESC}[0m"
done

# Virtual U=1 orange box (f=24 RGB_565, id=13) at row 3, col 20
printf '%b' "${ESC}_Gq=2,a=T,U=1,i=13,f=24,s=8,v=4,c=10,r=4;${B64_RGB}${ST}"
for ((r=0; r<4; r++)); do
    printf '%b' "${ESC}[$((r+3));20H${ESC}[38;2;0;0;13m"
    for ((c=0; c<10; c++)); do printf '\U0010EEEE\u0305'; done
    printf '%b' "${ESC}[0m"
done

# Missing ID + high combining diacritics (must show tight empty [])
printf '%b' "${ESC}[9;5HMissing ID: [${ESC}[38;2;0;0;99m\U0010EEEE\u0305\u20D0\uFE20${ESC}[0m]"
printf '%b' "${ESC}[11;1HCheck: GREEN box left, ORANGE box right, clean top-left, tight []. Press Enter to clear..."
read -r _
printf '%b' "${ESC}_Ga=d,d=a${ST}${ESC}[2J${ESC}[HCleared! No image remnants should remain.\n"
