# Claude PR 리뷰 초기 설정

운영 방법은 [Claude 코드 리뷰 운영 가이드](./CLAUDE_REVIEW.md), 방식별 설계와 현재
검증 수준은 [Claude 코드 리뷰 설계, 현황과 개선안](./CLAUDE_REVIEW_ARCHITECTURE.md)을
참고한다.

## 1. Claude token 발급

로컬에서 Claude Code에 로그인한 뒤 token을 발급한다.

```bash
claude setup-token
```

## 2. GitHub Actions secret 저장

GitHub 저장소에서 다음 메뉴로 이동한다.

```text
Settings
→ Secrets and variables
→ Actions
→ New repository secret
```

- Name: `CLAUDE_CODE_OAUTH_TOKEN`
- Secret: 1번에서 발급받은 token

## 3. Claude GitHub App 설치

[Claude GitHub App](https://github.com/apps/claude)을 설치한다.

설치 대상을 선택할 때 **Only select repositories**를 선택하고 Claude 리뷰를 사용할
저장소를 추가한다. 조직 저장소는 관리자 승인이 필요할 수 있다.

## 4. GitHub Actions workflow 작성

`.github/workflows/claude-pr-review.yml`을 작성한다.

```yaml
name: Claude PR Review

on:
  issue_comment:
    types: [created]

jobs:
  review:
    if: |
      github.event.issue.pull_request != null &&
      github.event.comment.body == '/claude-review'
    runs-on: ubuntu-latest
    permissions:
      contents: read
      pull-requests: write
      issues: write
      id-token: write
    steps:
      - uses: actions/checkout@v7.0.1

      - uses: anthropics/claude-code-action@v1.0.184
        with:
          claude_code_oauth_token: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
          trigger_phrase: "/claude-review"
          claude_args: |
            --max-turns 20
            --append-system-prompt "PR을 읽기 전용으로 리뷰하고 결과를 한국어로 작성하라."
```

workflow를 기본 브랜치에 반영한 뒤 PR 댓글에 다음 명령을 입력한다.

```text
/claude-review
```
