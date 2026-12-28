# test (Fabric, Minecraft 26.3)

## Get the .jar
Option A (GitHub, nothing to install): upload this folder to a new repository
(include the hidden .github folder), open Actions > build, download "test-mod".

Option B (your PC, needs JDK 25): run `gradlew.bat build` (Windows) or
`./gradlew build`. The jar is in build/libs/ (use the one without "-sources").

## Install
Install Fabric Loader for 26.3, then put this jar and Fabric API in mods/.

## Commands (cheats/op required, survival mode, not Peaceful)
/test mace | sword | axe | spear | spearmace | cart | bow
/test clear
