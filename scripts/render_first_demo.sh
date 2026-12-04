#!/usr/bin/env bash
set -euo pipefail

repo_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
output="${1:-$repo_dir/docs/static/videos/kccli-quick-start-demo.mp4}"
font="/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
bold="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

mkdir -p "$(dirname "$output")"

ffmpeg -y -f lavfi -i color=c=0x07182d:s=1280x720:d=45:r=30 \
  -vf "drawbox=x=0:y=0:w=18:h=720:color=0x28d7c5:t=fill,
drawtext=fontfile=$bold:text='keycloak-config-cli':fontcolor=0x28d7c5:fontsize=34:x=70:y=55,
drawtext=fontfile=$bold:text='Keycloak configuration as code in 45 seconds':fontcolor=white:fontsize=48:x=70:y=210:enable='between(t,0,5)',
drawtext=fontfile=$font:text='A small, repeatable workflow — with verification':fontcolor=0xcbd5e1:fontsize=27:x=72:y=295:enable='between(t,0,5)',
drawtext=fontfile=$bold:text='1. Review realm.yaml in Git':fontcolor=white:fontsize=48:x=70:y=150:enable='between(t,5,13)',
drawtext=fontfile=$font:text='realm\: customer-portal':fontcolor=0xa7f3d0:fontsize=34:x=95:y=255:enable='between(t,5,13)',
drawtext=fontfile=$font:text='clients\:  customer-web':fontcolor=0xa7f3d0:fontsize=34:x=95:y=310:enable='between(t,5,13)',
drawtext=fontfile=$font:text='roles\:    customer-support':fontcolor=0xa7f3d0:fontsize=34:x=95:y=365:enable='between(t,5,13)',
drawtext=fontfile=$bold:text='2. Apply a pinned image':fontcolor=white:fontsize=48:x=70:y=135:enable='between(t,13,27)',
drawtext=fontfile=$font:text='docker run --rm --network host':fontcolor=0xe2e8f0:fontsize=27:x=90:y=245:enable='between(t,13,27)',
drawtext=fontfile=$font:text='  -e KEYCLOAK_URL=http\://localhost\:8080':fontcolor=0xe2e8f0:fontsize=27:x=90:y=295:enable='between(t,13,27)',
drawtext=fontfile=$font:text='  -v \$PWD/realm.yaml\:/config/realm.yaml\:ro':fontcolor=0xe2e8f0:fontsize=27:x=90:y=345:enable='between(t,13,27)',
drawtext=fontfile=$font:text='  adorsys/keycloak-config-cli\:6.6.0-26.8.1':fontcolor=0xa7f3d0:fontsize=27:x=90:y=395:enable='between(t,13,27)',
drawtext=fontfile=$bold:text='3. Re-run and verify independently':fontcolor=white:fontsize=46:x=70:y=160:enable='between(t,27,39)',
drawtext=fontfile=$font:text='✓ second import succeeds':fontcolor=0xa7f3d0:fontsize=34:x=100:y=270:enable='between(t,27,39)',
drawtext=fontfile=$font:text='✓ Admin API confirms realm, client and role':fontcolor=0xa7f3d0:fontsize=34:x=100:y=330:enable='between(t,27,39)',
drawtext=fontfile=$font:text='✓ failures stop the pipeline':fontcolor=0xa7f3d0:fontsize=34:x=100:y=390:enable='between(t,27,39)',
drawtext=fontfile=$bold:text='Copy the verified example':fontcolor=white:fontsize=50:x=70:y=190:enable='between(t,39,45)',
drawtext=fontfile=$font:text='adorsys.github.io/keycloak-config-cli/quick-start/':fontcolor=0x28d7c5:fontsize=30:x=72:y=285:enable='between(t,39,45)',
drawtext=fontfile=$font:text='Exact versions. Reviewable state. Independent checks.':fontcolor=0xcbd5e1:fontsize=28:x=72:y=355:enable='between(t,39,45)'" \
  -c:v libx264 -preset medium -crf 23 -pix_fmt yuv420p -movflags +faststart \
  -an "$output"

printf 'Rendered %s\n' "$output"
