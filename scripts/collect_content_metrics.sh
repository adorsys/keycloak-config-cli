#!/usr/bin/env bash
set -euo pipefail

output="${1:-content-metrics.json}"
repository="${KC_CONFIG_CLI_REPOSITORY:-adorsys/keycloak-config-cli}"
video="${KC_CONFIG_CLI_VIDEO:-docs/static/videos/kccli-quick-start-demo.mp4}"

command -v gh >/dev/null
command -v jq >/dev/null

repo_json="$(gh api "repos/$repository")"
discussions_json="$(gh api --paginate "repos/$repository/discussions" | jq -s '
  add // [] |
  {
    discussion_count: length,
    comment_count: (map(.comments) | add // 0),
    latest_update: (map(.updated_at) | max // null)
  }
')"

video_duration="null"
video_size="null"
if test -f "$video" && command -v ffprobe >/dev/null; then
  video_duration="$(ffprobe -v error -show_entries format=duration -of default=noprint_wrappers=1:nokey=1 "$video")"
  video_size="$(wc -c < "$video" | tr -d ' ')"
fi

jq -n \
  --arg collected_at "$(date --utc +%Y-%m-%dT%H:%M:%SZ)" \
  --arg repository "$repository" \
  --argjson repo "$repo_json" \
  --argjson discussions "$discussions_json" \
  --arg video "$video" \
  --argjson video_duration "$video_duration" \
  --argjson video_size "$video_size" \
  '{
    collected_at: $collected_at,
    repository: $repository,
    github: {
      stars: $repo.stargazers_count,
      forks: $repo.forks_count,
      watchers: $repo.subscribers_count,
      open_issues_and_pull_requests: $repo.open_issues_count,
      repository_updated_at: $repo.updated_at,
      discussions: $discussions
    },
    video_asset: {
      path: $video,
      duration_seconds: $video_duration,
      bytes: $video_size
    }
  }' > "$output"

printf 'Wrote %s\n' "$output"
