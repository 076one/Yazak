set -e
. /tmp/a/bin/env.sh
P=/workspace/work/yazak/app; cd $P
B=/tmp/cb_yz; rm -rf $B; mkdir -p $B/gen $B/classes $B/dex
AJ=/tmp/a/android-10/android.jar
aapt package -f -M AndroidManifest.xml -S res -A assets -I $AJ -F $B/app.unsigned.apk -J $B/gen
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath $AJ -classpath $AJ -d $B/classes $(find $B/gen -name R.java) $(find src -name '*.java') > $B/javac.log 2>&1 || { cat $B/javac.log; exit 1; }
java -cp /tmp/a/r8.jar com.android.tools.r8.D8 --lib $AJ --min-api 21 --release --output $B/dex $(find $B/classes -name '*.class')
cd $B/dex && aapt add ../app.unsigned.apk classes.dex >/dev/null
cd $B; zipalign -f 4 app.unsigned.apk app.aligned.apk
PW=$(cat $P/.kspass)
apksigner sign --ks $P/key.jks --ks-pass pass:$PW --key-pass pass:$PW --ks-key-alias vps --out $P/Yazak.apk app.aligned.apk
rm -f $P/Yazak.apk.idsig
apksigner verify $P/Yazak.apk && ls -la $P/Yazak.apk
