# foto.sh map naam [vergelijk]: every display to map/naam.N, and says which ones differ from vergelijk/naam.N
D=/data/local/tmp/beeld/$1; mkdir -p $D; n=0
for id in $(dumpsys SurfaceFlinger --display-id | grep '^Display ' | cut -d' ' -f2); do
  n=$((n+1)); screencap -d $id | gzip -1 > $D/$2.$n &
done; wait
[ -z "$3" ] || for f in $D/$2.*; do i=${f##*.}; cmp -s $f /data/local/tmp/beeld/$3/$2.$i || echo "scherm $i"; done
