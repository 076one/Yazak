# Yazak! Messenger (Android)

A Yahoo! Messenger–style chat client for Android, running on the Yazak server (MQTT 3.1.1 over public brokers).

**Developer:** vahid (076one)

## Features
- YM9-style sign-in, Friends list, chat rooms with Chatters list, private messages (PM)
- Yahoo! emoticons, including the hidden codes (loaded from Yahoo's server at runtime)
- Fonts, colors, bold/italic/underline, Ignore list, room owner Kick/Ban/Topic
- Account recovery with a security question; IDs checked on every server so they are never duplicated
- Auto route: WebSocket / TLS / TCP across emqx, HiveMQ and Mosquitto

## Download
Get the APK from [Releases](../../releases/latest).

## Note
Rooms run on free public MQTT brokers, so treat room messages as public.
