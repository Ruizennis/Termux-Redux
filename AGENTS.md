- When making small changes make easy commands I can quickly copy to do the things needed
- focus on getting it to compile along side the base termux app
- focus on removing bloat and making it a monobuild (termux style is included in the APK file)
- When requesting context make one command to get the main things you need to know
- when requesting context guess where it may be based on the file tree
```
file tree
.
├── AGENTS.md
├── app
│   └── app
│       ├── build.gradle
│       ├── proguard-rules.pro
│       ├── src
│       │   ├── main
│       │   │   ├── AndroidManifest.xml
│       │   │   ├── assets
│       │   │   │   └── styling
│       │   │   │       ├── colors
│       │   │   │       │   ├── argonaut.properties
│       │   │   │       │   ├── base16-3024-dark.properties
│       │   │   │       │   ├── base16-3024-light.properties
│       │   │   │       │   ├── base16-apathy-dark.properties
│       │   │   │       │   ├── base16-apathy-light.properties
│       │   │   │       │   ├── base16-ashes-dark.properties
│       │   │   │       │   ├── base16-ashes-light.properties
│       │   │   │       │   ├── base16-atelierdune-dark.properties
│       │   │   │       │   ├── base16-atelierdune-light.properties
│       │   │   │       │   ├── base16-atelierforest-dark.properties
│       │   │   │       │   ├── base16-atelierforest-light.properties
│       │   │   │       │   ├── base16-atelierheath-dark.properties
│       │   │   │       │   ├── base16-atelierheath-light.properties
│       │   │   │       │   ├── base16-atelierlakeside-dark.properties
│       │   │   │       │   ├── base16-atelierlakeside-light.properties
│       │   │   │       │   ├── base16-atelierseaside-dark.properties
│       │   │   │       │   ├── base16-atelierseaside-light.properties
│       │   │   │       │   ├── base16-bespin-dark.properties
│       │   │   │       │   ├── base16-bespin-light.properties
│       │   │   │       │   ├── base16-brewer-dark.properties
│       │   │   │       │   ├── base16-brewer-light.properties
│       │   │   │       │   ├── base16-bright-dark.properties
│       │   │   │       │   ├── base16-bright-light.properties
│       │   │   │       │   ├── base16-chalk-dark.properties
│       │   │   │       │   ├── base16-chalk-light.properties
│       │   │   │       │   ├── base16-codeschool-dark.properties
│       │   │   │       │   ├── base16-codeschool-light.properties
│       │   │   │       │   ├── base16-colors-dark.properties
│       │   │   │       │   ├── base16-colors-light.properties
│       │   │   │       │   ├── base16-default-dark.properties
│       │   │   │       │   ├── base16-default-light.properties
│       │   │   │       │   ├── base16-eighties-dark.properties
│       │   │   │       │   ├── base16-eighties-light.properties
│       │   │   │       │   ├── base16-embers-dark.properties
│       │   │   │       │   ├── base16-embers-light.properties
│       │   │   │       │   ├── base16-flat-dark.properties
│       │   │   │       │   ├── base16-flat-light.properties
│       │   │   │       │   ├── base16-google-dark.properties
│       │   │   │       │   ├── base16-google-light.properties
│       │   │   │       │   ├── base16-grayscale-dark.properties
│       │   │   │       │   ├── base16-grayscale-light.properties
│       │   │   │       │   ├── base16-greenscreen-dark.properties
│       │   │   │       │   ├── base16-greenscreen-light.properties
│       │   │   │       │   ├── base16-harmonic16-dark.properties
│       │   │   │       │   ├── base16-harmonic16-light.properties
│       │   │   │       │   ├── base16-isotope-dark.properties
│       │   │   │       │   ├── base16-isotope-light.properties
│       │   │   │       │   ├── base16-londontube-dark.properties
│       │   │   │       │   ├── base16-londontube-light.properties
│       │   │   │       │   ├── base16-marrakesh-dark.properties
│       │   │   │       │   ├── base16-marrakesh-light.properties
│       │   │   │       │   ├── base16-materia.properties
│       │   │   │       │   ├── base16-materia.txt
│       │   │   │       │   ├── base16-mocha-dark.properties
│       │   │   │       │   ├── base16-mocha-light.properties
│       │   │   │       │   ├── base16-monokai-dark.properties
│       │   │   │       │   ├── base16-monokai-light.properties
│       │   │   │       │   ├── base16-ocean-dark.properties
│       │   │   │       │   ├── base16-ocean-light.properties
│       │   │   │       │   ├── base16-one-dark.properties
│       │   │   │       │   ├── base16-one-light.properties
│       │   │   │       │   ├── base16-paraiso-dark.properties
│       │   │   │       │   ├── base16-paraiso-light.properties
│       │   │   │       │   ├── base16-railscasts-dark.properties
│       │   │   │       │   ├── base16-railscasts-light.properties
│       │   │   │       │   ├── base16-shapeshifter-dark.properties
│       │   │   │       │   ├── base16-shapeshifter-light.properties
│       │   │   │       │   ├── base16-snazzy.properties
│       │   │   │       │   ├── base16-solarized-dark.properties
│       │   │   │       │   ├── base16-solarized-light.properties
│       │   │   │       │   ├── base16-summerfruit-dark.properties
│       │   │   │       │   ├── base16-summerfruit-light.properties
│       │   │   │       │   ├── base16-tomorrow-dark.properties
│       │   │   │       │   ├── base16-tomorrow-light.properties
│       │   │   │       │   ├── base16-twilight-dark.properties
│       │   │   │       │   ├── base16-twilight-light.properties
│       │   │   │       │   ├── black-on-white.properties
│       │   │   │       │   ├── catppuccin-frappe.properties
│       │   │   │       │   ├── catppuccin-frappe.txt
│       │   │   │       │   ├── catppuccin-latte.properties
│       │   │   │       │   ├── catppuccin-latte.txt
│       │   │   │       │   ├── catppuccin-macchiato.properties
│       │   │   │       │   ├── catppuccin-macchiato.txt
│       │   │   │       │   ├── catppuccin-mocha.properties
│       │   │   │       │   ├── catppuccin-mocha.txt
│       │   │   │       │   ├── catppuccin.txt
│       │   │   │       │   ├── dracula.properties
│       │   │   │       │   ├── e-ink-color.properties
│       │   │   │       │   ├── e-ink.properties
│       │   │   │       │   ├── gnometerm-new.properties
│       │   │   │       │   ├── gnometerm.properties
│       │   │   │       │   ├── gotham.properties
│       │   │   │       │   ├── gruvbox-dark.properties
│       │   │   │       │   ├── gruvbox-light.properties
│       │   │   │       │   ├── gruvbox-material-dark-hard.properties
│       │   │   │       │   ├── gruvbox-material-dark-medium.properties
│       │   │   │       │   ├── gruvbox-material-dark-soft.properties
│       │   │   │       │   ├── gruvbox-material-light-hard.properties
│       │   │   │       │   ├── gruvbox-material-light-medium.properties
│       │   │   │       │   ├── gruvbox-material-light-soft.properties
│       │   │   │       │   ├── iceberg.properties
│       │   │   │       │   ├── material.properties
│       │   │   │       │   ├── nancy.properties
│       │   │   │       │   ├── neon.properties
│       │   │   │       │   ├── nord.properties
│       │   │   │       │   ├── nord.txt
│       │   │   │       │   ├── rosé-pine-dawn.properties
│       │   │   │       │   ├── rosé-pine-moon.properties
│       │   │   │       │   ├── rosé-pine.properties
│       │   │   │       │   ├── rydgel.properties
│       │   │   │       │   ├── smyck.properties
│       │   │   │       │   ├── smyck.txt
│       │   │   │       │   ├── solarized-dark.properties
│       │   │   │       │   ├── solarized-light.properties
│       │   │   │       │   ├── spacemacs.properties
│       │   │   │       │   ├── tokyonight-dark.properties
│       │   │   │       │   ├── tokyonight-day.properties
│       │   │   │       │   ├── tomorrow-night.properties
│       │   │   │       │   ├── ubuntu.properties
│       │   │   │       │   ├── white-on-black.properties
│       │   │   │       │   ├── wild-cherry.properties
│       │   │   │       │   └── zenburn.properties
│       │   │   │       └── fonts
│       │   │   │           ├── Anonymous-Pro.ttf
│       │   │   │           ├── Bedstead-Condensed.ttf
│       │   │   │           ├── Bedstead-Condensed.txt
│       │   │   │           ├── CascadiaCode.ttf
│       │   │   │           ├── CascadiaCode.txt
│       │   │   │           ├── Courier-Prime.ttf
│       │   │   │           ├── D2-Coding.ttf
│       │   │   │           ├── D2-Coding.txt
│       │   │   │           ├── DejaVu-Sans-Mono.ttf
│       │   │   │           ├── Fantasque-Sans-Mono.ttf
│       │   │   │           ├── Fantasque-Sans-Mono.txt
│       │   │   │           ├── Fira-Code.ttf
│       │   │   │           ├── Fira-Code.txt
│       │   │   │           ├── Fira-Mono.ttf
│       │   │   │           ├── GNU-FreeFont.ttf
│       │   │   │           ├── Go-Mono.ttf
│       │   │   │           ├── Hack.ttf
│       │   │   │           ├── Hack.txt
│       │   │   │           ├── Hermit.ttf
│       │   │   │           ├── Inconsolata.ttf
│       │   │   │           ├── Iosevka.ttf
│       │   │   │           ├── Iosevka.txt
│       │   │   │           ├── JetBrains-Mono.ttf
│       │   │   │           ├── JetBrains-Mono.txt
│       │   │   │           ├── Liberation-Mono.ttf
│       │   │   │           ├── Meslo.ttf
│       │   │   │           ├── Meslo.txt
│       │   │   │           ├── Monofur.ttf
│       │   │   │           ├── Monofur.txt
│       │   │   │           ├── Monoid.ttf
│       │   │   │           ├── OpenDyslexic.ttf
│       │   │   │           ├── Roboto-Mono.ttf
│       │   │   │           ├── Source-Code-Pro.ttf
│       │   │   │           ├── Terminus.ttf
│       │   │   │           ├── Terminus.txt
│       │   │   │           ├── Ubuntu-Mono.ttf
│       │   │   │           ├── Ubuntu-Mono.txt
│       │   │   │           └── Victor-Mono.ttf
│       │   │   ├── cpp
│       │   │   │   ├── Android.mk
│       │   │   │   ├── termux-bootstrap-zip.S
│       │   │   │   └── termux-bootstrap.c
│       │   │   ├── java
│       │   │   │   └── com
│       │   │   │       └── termux
│       │   │   │           ├── app
│       │   │   │           │   ├── activities
│       │   │   │           │   │   ├── HelpActivity.java
│       │   │   │           │   │   └── SettingsActivity.java
│       │   │   │           │   ├── api
│       │   │   │           │   │   └── file
│       │   │   │           │   │       └── FileReceiverActivity.java
│       │   │   │           │   ├── event
│       │   │   │           │   │   └── SystemEventReceiver.java
│       │   │   │           │   ├── fragments
│       │   │   │           │   │   └── settings
│       │   │   │           │   │       ├── termux
│       │   │   │           │   │       │   ├── DebuggingPreferencesFragment.java
│       │   │   │           │   │       │   ├── TerminalIOPreferencesFragment.java
│       │   │   │           │   │       │   └── TerminalViewPreferencesFragment.java
│       │   │   │           │   │       ├── termux_api
│       │   │   │           │   │       │   └── DebuggingPreferencesFragment.java
│       │   │   │           │   │       ├── termux_float
│       │   │   │           │   │       │   └── DebuggingPreferencesFragment.java
│       │   │   │           │   │       ├── termux_tasker
│       │   │   │           │   │       │   └── DebuggingPreferencesFragment.java
│       │   │   │           │   │       ├── termux_widget
│       │   │   │           │   │       │   └── DebuggingPreferencesFragment.java
│       │   │   │           │   │       ├── TermuxAPIPreferencesFragment.java
│       │   │   │           │   │       ├── TermuxFloatPreferencesFragment.java
│       │   │   │           │   │       ├── TermuxPreferencesFragment.java
│       │   │   │           │   │       ├── TermuxTaskerPreferencesFragment.java
│       │   │   │           │   │       └── TermuxWidgetPreferencesFragment.java
│       │   │   │           │   ├── models
│       │   │   │           │   │   └── UserAction.java
│       │   │   │           │   ├── RunCommandService.java
│       │   │   │           │   ├── terminal
│       │   │   │           │   │   ├── io
│       │   │   │           │   │   │   ├── FullScreenWorkAround.java
│       │   │   │           │   │   │   ├── KeyboardShortcut.java
│       │   │   │           │   │   │   ├── TerminalToolbarViewPager.java
│       │   │   │           │   │   │   └── TermuxTerminalExtraKeys.java
│       │   │   │           │   │   ├── TermuxActivityRootView.java
│       │   │   │           │   │   ├── TermuxSessionsListViewController.java
│       │   │   │           │   │   ├── TermuxTerminalSessionActivityClient.java
│       │   │   │           │   │   ├── TermuxTerminalSessionServiceClient.java
│       │   │   │           │   │   └── TermuxTerminalViewClient.java
│       │   │   │           │   ├── TermuxActivity.java
│       │   │   │           │   ├── TermuxApplication.java
│       │   │   │           │   ├── TermuxInstaller.java
│       │   │   │           │   ├── TermuxOpenReceiver.java
│       │   │   │           │   └── TermuxService.java
│       │   │   │           ├── filepicker
│       │   │   │           │   └── TermuxDocumentsProvider.java
│       │   │   │           └── styling
│       │   │   │               └── TermuxStyleActivity.kt
│       │   │   └── res
│       │   │       ├── drawable
│       │   │       │   ├── banner.png
│       │   │       │   ├── current_session.xml
│       │   │       │   ├── current_session_black.xml
│       │   │       │   ├── ic_foreground.xml
│       │   │       │   ├── ic_new_session.xml
│       │   │       │   ├── ic_service_notification.xml
│       │   │       │   ├── ic_settings.xml
│       │   │       │   ├── session_background_black_selected.xml
│       │   │       │   ├── session_background_selected.xml
│       │   │       │   ├── session_ripple.xml
│       │   │       │   ├── session_ripple_black.xml
│       │   │       │   └── terminal_scroll_shape.xml
│       │   │       ├── layout
│       │   │       │   ├── activity_settings.xml
│       │   │       │   ├── activity_termux.xml
│       │   │       │   ├── item_terminal_sessions_list.xml
│       │   │       │   ├── preference_markdown_text.xml
│       │   │       │   ├── redux_styling_layout.xml
│       │   │       │   ├── view_terminal_toolbar_extra_keys.xml
│       │   │       │   └── view_terminal_toolbar_text_input.xml
│       │   │       ├── mipmap-anydpi-v26
│       │   │       │   ├── ic_launcher.xml
│       │   │       │   └── ic_launcher_round.xml
│       │   │       ├── mipmap-hdpi
│       │   │       │   ├── ic_launcher.png
│       │   │       │   └── ic_launcher_round.png
│       │   │       ├── mipmap-mdpi
│       │   │       │   ├── ic_launcher.png
│       │   │       │   └── ic_launcher_round.png
│       │   │       ├── mipmap-xhdpi
│       │   │       │   ├── ic_launcher.png
│       │   │       │   └── ic_launcher_round.png
│       │   │       ├── mipmap-xxhdpi
│       │   │       │   ├── ic_launcher.png
│       │   │       │   └── ic_launcher_round.png
│       │   │       ├── mipmap-xxxhdpi
│       │   │       │   ├── ic_launcher.png
│       │   │       │   └── ic_launcher_round.png
│       │   │       ├── values
│       │   │       │   ├── attrs.xml
│       │   │       │   ├── colors.xml
│       │   │       │   ├── strings.xml
│       │   │       │   ├── styles.xml
│       │   │       │   └── themes.xml
│       │   │       ├── values-night
│       │   │       │   └── themes.xml
│       │   │       └── xml
│       │   │           ├── root_preferences.xml
│       │   │           ├── shortcuts.xml
│       │   │           ├── termux_api_debugging_preferences.xml
│       │   │           ├── termux_api_preferences.xml
│       │   │           ├── termux_debugging_preferences.xml
│       │   │           ├── termux_float_debugging_preferences.xml
│       │   │           ├── termux_float_preferences.xml
│       │   │           ├── termux_preferences.xml
│       │   │           ├── termux_tasker_debugging_preferences.xml
│       │   │           ├── termux_tasker_preferences.xml
│       │   │           ├── termux_terminal_io_preferences.xml
│       │   │           ├── termux_terminal_view_preferences.xml
│       │   │           ├── termux_widget_debugging_preferences.xml
│       │   │           └── termux_widget_preferences.xml
│       │   └── test
│       │       └── java
│       │           └── com
│       │               └── termux
│       │                   └── app
│       │                       ├── api
│       │                       │   └── file
│       │                       │       └── FileReceiverActivityTest.java
│       │                       └── TermuxActivityTest.java
│       └── testkey_untrusted.jks
├── art
│   ├── copy-to-other-apps.sh
│   ├── feature-graphic.svg
│   ├── generate-big-icon.sh
│   ├── generate-feature-graphic.sh
│   ├── generate-launcher-images.sh
│   ├── generate-tv-banner.sh
│   ├── ic_launcher.svg
│   ├── ic_launcher2.png
│   ├── ic_launcher2_round.png
│   └── tv-banner.svg
├── build.gradle
├── docs
│   └── en
│       └── index.md
├── fastlane
│   └── metadata
│       └── android
│           └── en-US
│               ├── full_description.txt
│               ├── images
│               │   ├── icon.png
│               │   └── phoneScreenshots
│               │       ├── 1.jpg
│               │       ├── 2.jpg
│               │       ├── 3.jpg
│               │       └── 4.jpg
│               └── short_description.txt
├── gradle
│   └── wrapper
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── gradle.properties
├── gradlew
├── gradlew.bat
├── jitpack.yml
├── LICENSE.md
├── patches
├── README.md
├── scripts
│   └── apply_redux.sh
├── SECURITY.md
├── settings.gradle
├── site
│   └── assets
│       └── sponsors
│           ├── cloudflare.png
│           ├── github.png
│           └── nlnet-ngi-mobifree.png
├── styling
│   ├── app
│   │   ├── build.gradle
│   │   ├── src
│   │   │   └── main
│   │   │       ├── AndroidManifest.xml
│   │   │       ├── assets
│   │   │       │   ├── colors
│   │   │       │   │   ├── argonaut.properties
│   │   │       │   │   ├── base16-3024-dark.properties
│   │   │       │   │   ├── base16-3024-light.properties
│   │   │       │   │   ├── base16-apathy-dark.properties
│   │   │       │   │   ├── base16-apathy-light.properties
│   │   │       │   │   ├── base16-ashes-dark.properties
│   │   │       │   │   ├── base16-ashes-light.properties
│   │   │       │   │   ├── base16-atelierdune-dark.properties
│   │   │       │   │   ├── base16-atelierdune-light.properties
│   │   │       │   │   ├── base16-atelierforest-dark.properties
│   │   │       │   │   ├── base16-atelierforest-light.properties
│   │   │       │   │   ├── base16-atelierheath-dark.properties
│   │   │       │   │   ├── base16-atelierheath-light.properties
│   │   │       │   │   ├── base16-atelierlakeside-dark.properties
│   │   │       │   │   ├── base16-atelierlakeside-light.properties
│   │   │       │   │   ├── base16-atelierseaside-dark.properties
│   │   │       │   │   ├── base16-atelierseaside-light.properties
│   │   │       │   │   ├── base16-bespin-dark.properties
│   │   │       │   │   ├── base16-bespin-light.properties
│   │   │       │   │   ├── base16-brewer-dark.properties
│   │   │       │   │   ├── base16-brewer-light.properties
│   │   │       │   │   ├── base16-bright-dark.properties
│   │   │       │   │   ├── base16-bright-light.properties
│   │   │       │   │   ├── base16-chalk-dark.properties
│   │   │       │   │   ├── base16-chalk-light.properties
│   │   │       │   │   ├── base16-codeschool-dark.properties
│   │   │       │   │   ├── base16-codeschool-light.properties
│   │   │       │   │   ├── base16-colors-dark.properties
│   │   │       │   │   ├── base16-colors-light.properties
│   │   │       │   │   ├── base16-default-dark.properties
│   │   │       │   │   ├── base16-default-light.properties
│   │   │       │   │   ├── base16-eighties-dark.properties
│   │   │       │   │   ├── base16-eighties-light.properties
│   │   │       │   │   ├── base16-embers-dark.properties
│   │   │       │   │   ├── base16-embers-light.properties
│   │   │       │   │   ├── base16-flat-dark.properties
│   │   │       │   │   ├── base16-flat-light.properties
│   │   │       │   │   ├── base16-google-dark.properties
│   │   │       │   │   ├── base16-google-light.properties
│   │   │       │   │   ├── base16-grayscale-dark.properties
│   │   │       │   │   ├── base16-grayscale-light.properties
│   │   │       │   │   ├── base16-greenscreen-dark.properties
│   │   │       │   │   ├── base16-greenscreen-light.properties
│   │   │       │   │   ├── base16-harmonic16-dark.properties
│   │   │       │   │   ├── base16-harmonic16-light.properties
│   │   │       │   │   ├── base16-isotope-dark.properties
│   │   │       │   │   ├── base16-isotope-light.properties
│   │   │       │   │   ├── base16-londontube-dark.properties
│   │   │       │   │   ├── base16-londontube-light.properties
│   │   │       │   │   ├── base16-marrakesh-dark.properties
│   │   │       │   │   ├── base16-marrakesh-light.properties
│   │   │       │   │   ├── base16-materia.properties
│   │   │       │   │   ├── base16-materia.txt
│   │   │       │   │   ├── base16-mocha-dark.properties
│   │   │       │   │   ├── base16-mocha-light.properties
│   │   │       │   │   ├── base16-monokai-dark.properties
│   │   │       │   │   ├── base16-monokai-light.properties
│   │   │       │   │   ├── base16-ocean-dark.properties
│   │   │       │   │   ├── base16-ocean-light.properties
│   │   │       │   │   ├── base16-one-dark.properties
│   │   │       │   │   ├── base16-one-light.properties
│   │   │       │   │   ├── base16-paraiso-dark.properties
│   │   │       │   │   ├── base16-paraiso-light.properties
│   │   │       │   │   ├── base16-railscasts-dark.properties
│   │   │       │   │   ├── base16-railscasts-light.properties
│   │   │       │   │   ├── base16-shapeshifter-dark.properties
│   │   │       │   │   ├── base16-shapeshifter-light.properties
│   │   │       │   │   ├── base16-snazzy.properties
│   │   │       │   │   ├── base16-solarized-dark.properties
│   │   │       │   │   ├── base16-solarized-light.properties
│   │   │       │   │   ├── base16-summerfruit-dark.properties
│   │   │       │   │   ├── base16-summerfruit-light.properties
│   │   │       │   │   ├── base16-tomorrow-dark.properties
│   │   │       │   │   ├── base16-tomorrow-light.properties
│   │   │       │   │   ├── base16-twilight-dark.properties
│   │   │       │   │   ├── base16-twilight-light.properties
│   │   │       │   │   ├── black-on-white.properties
│   │   │       │   │   ├── catppuccin-frappe.properties
│   │   │       │   │   ├── catppuccin-frappe.txt ⇒ catppuccin.txt
│   │   │       │   │   ├── catppuccin-latte.properties
│   │   │       │   │   ├── catppuccin-latte.txt ⇒ catppuccin.txt
│   │   │       │   │   ├── catppuccin-macchiato.properties
│   │   │       │   │   ├── catppuccin-macchiato.txt ⇒ catppuccin.txt
│   │   │       │   │   ├── catppuccin-mocha.properties
│   │   │       │   │   ├── catppuccin-mocha.txt ⇒ catppuccin.txt
│   │   │       │   │   ├── catppuccin.txt
│   │   │       │   │   ├── dracula.properties
│   │   │       │   │   ├── e-ink-color.properties
│   │   │       │   │   ├── e-ink.properties
│   │   │       │   │   ├── gnometerm-new.properties
│   │   │       │   │   ├── gnometerm.properties
│   │   │       │   │   ├── gotham.properties
│   │   │       │   │   ├── gruvbox-dark.properties
│   │   │       │   │   ├── gruvbox-light.properties
│   │   │       │   │   ├── gruvbox-material-dark-hard.properties
│   │   │       │   │   ├── gruvbox-material-dark-medium.properties
│   │   │       │   │   ├── gruvbox-material-dark-soft.properties
│   │   │       │   │   ├── gruvbox-material-light-hard.properties
│   │   │       │   │   ├── gruvbox-material-light-medium.properties
│   │   │       │   │   ├── gruvbox-material-light-soft.properties
│   │   │       │   │   ├── iceberg.properties
│   │   │       │   │   ├── material.properties
│   │   │       │   │   ├── nancy.properties
│   │   │       │   │   ├── neon.properties
│   │   │       │   │   ├── nord.properties
│   │   │       │   │   ├── nord.txt
│   │   │       │   │   ├── rosé-pine-dawn.properties
│   │   │       │   │   ├── rosé-pine-moon.properties
│   │   │       │   │   ├── rosé-pine.properties
│   │   │       │   │   ├── rydgel.properties
│   │   │       │   │   ├── smyck.properties
│   │   │       │   │   ├── smyck.txt
│   │   │       │   │   ├── solarized-dark.properties
│   │   │       │   │   ├── solarized-light.properties
│   │   │       │   │   ├── spacemacs.properties
│   │   │       │   │   ├── tokyonight-dark.properties
│   │   │       │   │   ├── tokyonight-day.properties
│   │   │       │   │   ├── tomorrow-night.properties
│   │   │       │   │   ├── ubuntu.properties
│   │   │       │   │   ├── white-on-black.properties
│   │   │       │   │   ├── wild-cherry.properties
│   │   │       │   │   └── zenburn.properties
│   │   │       │   └── fonts
│   │   │       │       ├── Anonymous-Pro.ttf
│   │   │       │       ├── Bedstead-Condensed.ttf
│   │   │       │       ├── Bedstead-Condensed.txt
│   │   │       │       ├── CascadiaCode.ttf
│   │   │       │       ├── CascadiaCode.txt
│   │   │       │       ├── Courier-Prime.ttf
│   │   │       │       ├── D2-Coding.ttf
│   │   │       │       ├── D2-Coding.txt
│   │   │       │       ├── DejaVu-Sans-Mono.ttf
│   │   │       │       ├── Fantasque-Sans-Mono.ttf
│   │   │       │       ├── Fantasque-Sans-Mono.txt
│   │   │       │       ├── Fira-Code.ttf
│   │   │       │       ├── Fira-Code.txt
│   │   │       │       ├── Fira-Mono.ttf
│   │   │       │       ├── GNU-FreeFont.ttf
│   │   │       │       ├── Go-Mono.ttf
│   │   │       │       ├── Hack.ttf
│   │   │       │       ├── Hack.txt
│   │   │       │       ├── Hermit.ttf
│   │   │       │       ├── Inconsolata.ttf
│   │   │       │       ├── Iosevka.ttf
│   │   │       │       ├── Iosevka.txt
│   │   │       │       ├── JetBrains-Mono.ttf
│   │   │       │       ├── JetBrains-Mono.txt
│   │   │       │       ├── Liberation-Mono.ttf
│   │   │       │       ├── Meslo.ttf
│   │   │       │       ├── Meslo.txt
│   │   │       │       ├── Monofur.ttf
│   │   │       │       ├── Monofur.txt
│   │   │       │       ├── Monoid.ttf
│   │   │       │       ├── OpenDyslexic.ttf
│   │   │       │       ├── Roboto-Mono.ttf
│   │   │       │       ├── Source-Code-Pro.ttf
│   │   │       │       ├── Terminus.ttf
│   │   │       │       ├── Terminus.txt
│   │   │       │       ├── Ubuntu-Mono.ttf
│   │   │       │       ├── Ubuntu-Mono.txt
│   │   │       │       └── Victor-Mono.ttf
│   │   │       ├── java
│   │   │       │   └── com
│   │   │       │       └── termux
│   │   │       │           └── styling
│   │   │       │               └── TermuxStyleActivity.kt
│   │   │       └── res
│   │   │           ├── drawable
│   │   │           │   ├── ic_foreground.xml
│   │   │           │   └── ic_launcher.xml
│   │   │           ├── drawable-anydpi-v26
│   │   │           │   └── ic_launcher.xml
│   │   │           ├── layout
│   │   │           │   └── layout.xml
│   │   │           └── values
│   │   │               ├── strings.xml
│   │   │               └── styles.xml
│   │   └── testkey_untrusted.jks
│   ├── build.gradle
│   ├── fontpatcher-py3.patch
│   ├── gradle
│   │   └── wrapper
│   │       ├── gradle-wrapper.jar
│   │       └── gradle-wrapper.properties
│   ├── gradle.properties
│   ├── gradlew
│   ├── gradlew.bat
│   ├── LICENSE.md
│   ├── README.md
│   ├── SECURITY.md
│   ├── settings.gradle
│   ├── setup-fonts.sh
│   └── setup-nerd-fonts.sh
├── terminal-emulator
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src
│       ├── main
│       │   ├── AndroidManifest.xml
│       │   ├── java
│       │   │   └── com
│       │   │       └── termux
│       │   │           └── terminal
│       │   │               ├── AndroidUtils.java
│       │   │               ├── ByteQueue.java
│       │   │               ├── image
│       │   │               │   └── format
│       │   │               │       └── tiff
│       │   │               │           └── TiffImage.java
│       │   │               ├── ITermImage.java
│       │   │               ├── JNI.java
│       │   │               ├── KeyHandler.java
│       │   │               ├── Logger.java
│       │   │               ├── TerminalBitmap.java
│       │   │               ├── TerminalBuffer.java
│       │   │               ├── TerminalColors.java
│       │   │               ├── TerminalColorScheme.java
│       │   │               ├── TerminalEmulator.java
│       │   │               ├── TerminalOutput.java
│       │   │               ├── TerminalRow.java
│       │   │               ├── TerminalSession.java
│       │   │               ├── TerminalSessionClient.java
│       │   │               ├── TerminalSixel.java
│       │   │               ├── TextStyle.java
│       │   │               └── WcWidth.java
│       │   └── jni
│       │       ├── Android.mk
│       │       └── termux.c
│       └── test
│           └── java
│               └── com
│                   └── termux
│                       └── terminal
│                           ├── ApcTest.java
│                           ├── ByteQueueTest.java
│                           ├── ControlSequenceIntroducerTest.java
│                           ├── CursorAndScreenTest.java
│                           ├── DecSetTest.java
│                           ├── DeviceControlStringTest.java
│                           ├── HistoryTest.java
│                           ├── KeyHandlerTest.java
│                           ├── OperatingSystemControlTest.java
│                           ├── RectangularAreasTest.java
│                           ├── ResizeTest.java
│                           ├── ScreenBufferTest.java
│                           ├── ScrollRegionTest.java
│                           ├── TerminalRowTest.java
│                           ├── TerminalTest.java
│                           ├── TerminalTestCase.java
│                           ├── TextStyleTest.java
│                           ├── UnicodeInputTest.java
│                           └── WcWidthTest.java
├── terminal-view
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src
│       └── main
│           ├── AndroidManifest.xml
│           ├── java
│           │   └── com
│           │       └── termux
│           │           └── view
│           │               ├── GestureAndScaleRecognizer.java
│           │               ├── support
│           │               │   └── PopupWindowCompatGingerbread.java
│           │               ├── TerminalRenderer.java
│           │               ├── TerminalView.java
│           │               ├── TerminalViewClient.java
│           │               └── textselection
│           │                   ├── CursorController.java
│           │                   ├── TextSelectionCursorController.java
│           │                   └── TextSelectionHandleView.java
│           └── res
│               ├── drawable
│               │   ├── text_select_handle_left_material.xml
│               │   └── text_select_handle_right_material.xml
│               └── values
│                   └── strings.xml
└── termux-shared
    ├── build.gradle
    ├── LICENSE.md
    ├── proguard-rules.pro
    └── src
        ├── androidTest
        │   └── java
        │       └── com
        │           └── termux
        │               └── shared
        │                   └── ExampleInstrumentedTest.java
        └── main
            ├── AndroidManifest.xml
            ├── cpp
            │   ├── Android.mk
            │   ├── Application.mk
            │   └── local-socket.cpp
            ├── java
            │   └── com
            │       └── termux
            │           └── shared
            │               ├── activities
            │               │   ├── ReportActivity.java
            │               │   └── TextIOActivity.java
            │               ├── activity
            │               │   ├── ActivityErrno.java
            │               │   ├── ActivityUtils.java
            │               │   └── media
            │               │       └── AppCompatActivityUtils.java
            │               ├── android
            │               │   ├── AndroidUtils.java
            │               │   ├── FeatureFlagUtils.java
            │               │   ├── PackageUtils.java
            │               │   ├── PermissionUtils.java
            │               │   ├── PhantomProcessUtils.java
            │               │   ├── ProcessUtils.java
            │               │   ├── resource
            │               │   │   └── ResourceUtils.java
            │               │   ├── SELinuxUtils.java
            │               │   ├── SettingsProviderUtils.java
            │               │   └── UserUtils.java
            │               ├── crash
            │               │   └── CrashHandler.java
            │               ├── data
            │               │   ├── DataUtils.java
            │               │   └── IntentUtils.java
            │               ├── errors
            │               │   ├── Errno.java
            │               │   ├── Error.java
            │               │   └── FunctionErrno.java
            │               ├── file
            │               │   ├── filesystem
            │               │   │   ├── FileAttributes.java
            │               │   │   ├── FileKey.java
            │               │   │   ├── FilePermission.java
            │               │   │   ├── FilePermissions.java
            │               │   │   ├── FileTime.java
            │               │   │   ├── FileType.java
            │               │   │   ├── FileTypes.java
            │               │   │   ├── NativeDispatcher.java
            │               │   │   └── UnixConstants.java
            │               │   ├── FileUtils.java
            │               │   ├── FileUtilsErrno.java
            │               │   └── tests
            │               │       └── FileUtilsTests.java
            │               ├── interact
            │               │   ├── MessageDialogUtils.java
            │               │   └── ShareUtils.java
            │               ├── jni
            │               │   └── models
            │               │       └── JniResult.java
            │               ├── logger
            │               │   └── Logger.java
            │               ├── markdown
            │               │   └── MarkdownUtils.java
            │               ├── models
            │               │   ├── ReportInfo.java
            │               │   └── TextIOInfo.java
            │               ├── net
            │               │   ├── socket
            │               │   │   └── local
            │               │   │       ├── ILocalSocketManager.java
            │               │   │       ├── LocalClientSocket.java
            │               │   │       ├── LocalServerSocket.java
            │               │   │       ├── LocalSocketErrno.java
            │               │   │       ├── LocalSocketManager.java
            │               │   │       ├── LocalSocketManagerClientBase.java
            │               │   │       ├── LocalSocketRunConfig.java
            │               │   │       └── PeerCred.java
            │               │   ├── uri
            │               │   │   ├── UriScheme.java
            │               │   │   └── UriUtils.java
            │               │   └── url
            │               │       └── UrlUtils.java
            │               ├── notification
            │               │   └── NotificationUtils.java
            │               ├── reflection
            │               │   └── ReflectionUtils.java
            │               ├── settings
            │               │   ├── preferences
            │               │   │   ├── AppSharedPreferences.java
            │               │   │   └── SharedPreferenceUtils.java
            │               │   └── properties
            │               │       ├── SharedProperties.java
            │               │       └── SharedPropertiesParser.java
            │               ├── shell
            │               │   ├── am
            │               │   │   ├── AmSocketServer.java
            │               │   │   ├── AmSocketServerErrno.java
            │               │   │   └── AmSocketServerRunConfig.java
            │               │   ├── ArgumentTokenizer.java
            │               │   ├── command
            │               │   │   ├── environment
            │               │   │   │   ├── AndroidShellEnvironment.java
            │               │   │   │   ├── IShellEnvironment.java
            │               │   │   │   ├── ShellCommandShellEnvironment.java
            │               │   │   │   ├── ShellEnvironmentUtils.java
            │               │   │   │   ├── ShellEnvironmentVariable.java
            │               │   │   │   └── UnixShellEnvironment.java
            │               │   │   ├── ExecutionCommand.java
            │               │   │   ├── result
            │               │   │   │   ├── ResultConfig.java
            │               │   │   │   ├── ResultData.java
            │               │   │   │   ├── ResultSender.java
            │               │   │   │   └── ResultSenderErrno.java
            │               │   │   ├── runner
            │               │   │   │   └── app
            │               │   │   │       └── AppShell.java
            │               │   │   └── ShellCommandConstants.java
            │               │   ├── ShellUtils.java
            │               │   └── StreamGobbler.java
            │               ├── termux
            │               │   ├── crash
            │               │   │   └── TermuxCrashUtils.java
            │               │   ├── data
            │               │   │   └── TermuxUrlUtils.java
            │               │   ├── extrakeys
            │               │   │   ├── ExtraKeyButton.java
            │               │   │   ├── ExtraKeysConstants.java
            │               │   │   ├── ExtraKeysInfo.java
            │               │   │   ├── ExtraKeysView.java
            │               │   │   ├── SpecialButton.java
            │               │   │   └── SpecialButtonState.java
            │               │   ├── file
            │               │   │   └── TermuxFileUtils.java
            │               │   ├── interact
            │               │   │   └── TextInputDialogUtils.java
            │               │   ├── models
            │               │   │   └── UserAction.java
            │               │   ├── notification
            │               │   │   └── TermuxNotificationUtils.java
            │               │   ├── plugins
            │               │   │   └── TermuxPluginUtils.java
            │               │   ├── settings
            │               │   │   ├── preferences
            │               │   │   │   ├── TermuxAPIAppSharedPreferences.java
            │               │   │   │   ├── TermuxAppSharedPreferences.java
            │               │   │   │   ├── TermuxBootAppSharedPreferences.java
            │               │   │   │   ├── TermuxFloatAppSharedPreferences.java
            │               │   │   │   ├── TermuxPreferenceConstants.java
            │               │   │   │   ├── TermuxStylingAppSharedPreferences.java
            │               │   │   │   ├── TermuxTaskerAppSharedPreferences.java
            │               │   │   │   └── TermuxWidgetAppSharedPreferences.java
            │               │   │   └── properties
            │               │   │       ├── TermuxAppSharedProperties.java
            │               │   │       ├── TermuxPropertyConstants.java
            │               │   │       └── TermuxSharedProperties.java
            │               │   ├── shell
            │               │   │   ├── am
            │               │   │   │   └── TermuxAmSocketServer.java
            │               │   │   ├── command
            │               │   │   │   ├── environment
            │               │   │   │   │   ├── TermuxAPIShellEnvironment.java
            │               │   │   │   │   ├── TermuxAppShellEnvironment.java
            │               │   │   │   │   ├── TermuxShellCommandShellEnvironment.java
            │               │   │   │   │   └── TermuxShellEnvironment.java
            │               │   │   │   └── runner
            │               │   │   │       └── terminal
            │               │   │   │           └── TermuxSession.java
            │               │   │   ├── TermuxShellManager.java
            │               │   │   └── TermuxShellUtils.java
            │               │   ├── terminal
            │               │   │   ├── io
            │               │   │   │   ├── BellHandler.java
            │               │   │   │   └── TerminalExtraKeys.java
            │               │   │   ├── TermuxTerminalSessionClientBase.java
            │               │   │   └── TermuxTerminalViewClientBase.java
            │               │   ├── TermuxBootstrap.java
            │               │   ├── TermuxConstants.java
            │               │   ├── TermuxUtils.java
            │               │   └── theme
            │               │       └── TermuxThemeUtils.java
            │               ├── theme
            │               │   ├── NightMode.java
            │               │   └── ThemeUtils.java
            │               └── view
            │                   ├── KeyboardUtils.java
            │                   └── ViewUtils.java
            └── res
                ├── drawable
                │   ├── ic_copy.xml
                │   ├── ic_error_notification.xml
                │   ├── ic_info.xml
                │   ├── ic_settings.xml
                │   └── ic_share.xml
                ├── layout
                │   ├── activity_report.xml
                │   ├── activity_text_io.xml
                │   ├── dialog_show_message.xml
                │   ├── markdown_adapter_node_code_block.xml
                │   ├── markdown_adapter_node_default.xml
                │   └── partial_primary_toolbar.xml
                ├── menu
                │   ├── menu_report.xml
                │   └── menu_text_io.xml
                ├── raw
                │   ├── apt_info_script.sh
                │   ├── bell.ogg
                │   └── keep.xml
                ├── values
                │   ├── attrs.xml
                │   ├── colors.xml
                │   ├── dimens.xml
                │   ├── strings.xml
                │   ├── styles.xml
                │   └── themes.xml
                └── values-night
                    └── themes.xml
```