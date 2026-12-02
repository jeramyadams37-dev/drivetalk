cd ~/drivetalk
read -p "GitHub username [jeramyadams37-dev]: " U; U=${U:-jeramyadams37-dev}
read -sp "GitHub token (needs repo + workflow): " T; echo
[ -d .git ] || git init -q -b main
git add -A; git -c user.name=AtotheI -c user.email=dev@atothei.app commit -qm "DriveTalk" 2>/dev/null
curl -s -H "Authorization: token $T" https://api.github.com/user/repos -d '{"name":"drivetalk"}' | grep -E '"full_name"|"message"'
git remote remove origin 2>/dev/null
git remote add origin https://$U:$T@github.com/$U/drivetalk.git
git push -u origin main -f
git remote set-url origin https://github.com/$U/drivetalk.git
echo; echo "Build progress: https://github.com/$U/drivetalk/actions"
echo "APK download:   https://github.com/$U/drivetalk/releases"
