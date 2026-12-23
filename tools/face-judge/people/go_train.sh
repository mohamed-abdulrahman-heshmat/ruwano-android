# go_train.sh TAG args...: trains, and goes on from the last saved place if the card hangs
tag=$4; for k in $(seq 1 25); do RESUME=1 HF_HUB_OFFLINE=1 PYTHONUTF8=1 ./venv/Scripts/python.exe -W ignore train.py "$@" >> $tag.log 2>&1; c=$?; [ $c = 0 ] && exit 0; echo "stopped with $c, try $k" >> $tag.log; sleep 20; done; exit 1
