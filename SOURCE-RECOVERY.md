# Source recovery verification

The 1.0.1 source archive was identified by its exact version, and its companion JAR matches the SHA-256 recorded in REVIEW.md.

- Source ZIP SHA-256: `7f86ecd1106a798dd481bce04a62f148f78cbc43e5bedceca85e844c3a04d9c3`
- Reviewed JAR SHA-256: `cb0de5f30834696b788a7407d79c839b9f4e4bf6cc6d1229ffd955e7d40378fc`
- Both recovered resources match the reviewed JAR and the existing reference files byte-for-byte.

The recovered source was compiled locally with checksum-verified Temurin JDK 21.0.13.1+2 and the official Spigot API snapshot `1.21.1-R0.1-20241022.152140-54` (shaded API SHA-1 verified). The command was `javac --release 21 -g:lines,source -encoding UTF-8 -classpath <spigot-api-jar> -d <output> <source-file>`. Both resulting class files are byte-for-byte identical to the reviewed JAR:

| Class | SHA-256 |
|---|---|
| TutorialVillagerPlugin.class | `95ab87a69fcc5f380eefc637622ca168c59d68121b535f5e78cebf18177b4341` |
| TutorialVillagerPlugin$TutorialNpc.class | `241260f73935abe68e9619f6be3c8bc0a152080f21853e7f63686fa7c9257811` |

The runtime source and resources are verbatim archive files. Maven and CI build recipes are newly added. No runtime behavior changes or live server verification are claimed. Existing review findings remain unresolved.
