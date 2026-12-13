# Third-party software in the kumapie desktop app

kumapie is free software under the GNU GPL v3 (see LICENSE.txt). The Windows installer also contains the programs and
libraries below, each under its own licence. Their source code is available from the links.

| Component | What it does here | Licence | Source |
|---|---|---|---|
| Java runtime (OpenJDK, packaged by jpackage) | runs the app | GPL v2 with the Classpath Exception | https://openjdk.org |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, atomicfu | language runtime | Apache 2.0 | https://github.com/JetBrains/kotlin, https://github.com/Kotlin |
| Compose Multiplatform, Skiko, AndroidX runtime/lifecycle/savedstate/collection/annotation | user interface | Apache 2.0 | https://github.com/JetBrains/compose-multiplatform |
| JetBrains Runtime API (jbr-api), JetBrains annotations | runtime helpers | Apache 2.0 | https://github.com/JetBrains |
| JSpecify annotations, Error Prone annotations | annotations | Apache 2.0 | https://jspecify.dev, https://errorprone.info |
| JCEF via jcefmaven (me.friwi), Chromium Embedded Framework, Chromium | Hachidori popup (embedded browser) | BSD 3-clause (JCEF, CEF); Chromium: BSD and other open-source licences listed in its credits | https://github.com/jcefmaven/jcefmaven, https://bitbucket.org/chromiumembedded |
| JOGL, GlueGen runtime (me.friwi builds) | OpenGL bindings for JCEF's off-screen browser | BSD 2-clause (JOGL also has other compatible parts listed in its LICENSE.txt) | https://jogamp.org |
| Hachidori (fork of Yomitan) | dictionary popup | GPL v3 | https://github.com/Pedrubik2000/hachidori |
| hoshidicts | dictionary engine | GPL v3 | https://github.com/Pedrubik2000/hachidori (third_party/hoshidicts) |
| xxHash | hashing in hoshidicts | BSD 2-clause | https://github.com/Cyan4973/xxHash |
| Zstandard | compression in hoshidicts | BSD 3-clause | https://github.com/facebook/zstd |
| KumaHub | cards, sync, word splitter | GPL v3 | https://github.com/Pedrubik2000/kumahub |
| vlcj, vlcj-natives | video playback bindings | GPL v3 | https://github.com/caprica/vlcj |
| libVLC (VideoLAN), when bundled | video playback | LGPL v2.1 or later | https://www.videolan.org/vlc/libvlc.html |
| JNA, JNA Platform | native calls | Apache 2.0 (or LGPL 2.1) | https://github.com/java-native-access/jna |
| Sudachi, jdartsclone | Japanese word splitting | Apache 2.0 | https://github.com/WorksApplications/Sudachi |
| SQLite JDBC (xerial), SQLite | card store | Apache 2.0; SQLite is public domain | https://github.com/xerial/sqlite-jdbc |
| JSON-Java (org.json) | JSON | Public domain (since 2024 releases) | https://github.com/stleary/JSON-java |
| Gson | JSON | Apache 2.0 | https://github.com/google/gson |
| javax.json 1.1.4 (Glassfish) | JSON | CDDL 1.1 or GPL v2 with the Classpath Exception | https://github.com/eclipse-ee4j/jsonp |
| OkHttp, Okio | HTTP (JCEF download) | Apache 2.0 | https://github.com/square/okhttp |
| Apache Commons Compress, IO, Lang, Codec | archives and helpers | Apache 2.0 | https://commons.apache.org |
| torrsrv (kumapie's torrent sidecar) | torrent streaming | GPL v3 (kumapie) | tools/torrsrv in this repository |
| anacrolix/torrent and its Go dependencies | torrent engine inside torrsrv | MPL 2.0 (anacrolix); others BSD/MIT/Apache 2.0 as listed in tools/torrsrv/go.sum | https://github.com/anacrolix/torrent |

Downloaded on first use, not inside the installer: the JCEF/Chromium browser bundle (same licences as above) and
the Japanese word dictionary (Sudachi core dictionary, Apache 2.0; Jiten splitter data).
