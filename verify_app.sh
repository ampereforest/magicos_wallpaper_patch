#!/system/bin/sh
# Let Android's own verifier read every class of a rebuilt app; fails if a class would crash with VerifyError.
# verify_app.sh WORK_DIR INSTALLED_APK NEW_APK        (WORK_DIR: framework-magic.jar and boot/ with the boot image compiled for it)
work=$1; installed=$2; new=$3
bcp=$(echo $BOOTCLASSPATH | sed "s#/system/framework/framework-magic.jar#$work/framework-magic.jar#")
logcat -c
if dex2oat64 --runtime-arg -Xbootclasspath:$bcp --runtime-arg -Xbootclasspath-locations:$BOOTCLASSPATH \
    --boot-image=$work/boot/boot.art --dex-file=$new --dex-location=$installed --class-loader-context="PCL[]" \
    --oat-file=$work/verify.odex --oat-location=$work/verify.odex --instruction-set=arm64 --compiler-filter=verify \
    --abort-on-hard-verifier-error --runtime-arg -Xms64m --runtime-arg -Xmx512m -j6 2>$work/verify.txt
then echo "VERIFIED $(basename $installed)"
else echo "REJECTED $(basename $installed)"; cat $work/verify.txt | tail -5; logcat -d | grep -iE "verif|reject" | cut -c1-300 | head -8
fi
rm -f $work/verify.*
