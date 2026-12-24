# Termux Redux Testing Build Tests

These scripts test new and experimental features in the Termux Redux testing build (`com.reduxT`).
They do not affect your app configuration or data and can be safely removed anytime:

    rm -rf ~/TESTS

## Suites
- `kitty/kitty_protocol_test.sh` — Automated Kitty Graphics Protocol checks (replies, chunking, `f=24`/`f=32`, `U=1`, `d=i`/`d=I`, path security, rapid toggle stress).
- `kitty/kitty_visual_test.sh` — Quick visual check for `U=1` + `U+10EEEE` placement, diacritic swallowing, `f=24` RGB_565 rendering, and immediate `d=a` clear.
