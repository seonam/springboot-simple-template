# Claude 코드 리뷰 운영 가이드

이 저장소에는 세 가지 수동 코드 리뷰 명령이 있다.

| 명령 | 목적 | 예상 비용 |
|---|---|---|
| `/claude-review` | 기존 단일 Claude 리뷰 기준선 | 낮음 |
| `/claude-review-with-plugin` | Anthropic 공식 `code-review` 플러그인 비교 | 높음 |
| `/claude-review-with-graph` | 명시적 3-node 프로덕션 리뷰 그래프 | 중간 |

세 명령은 PR의 일반 댓글, inline review comment 또는 review body에 정확히 한 줄로 작성한다.
`OWNER`, `MEMBER`, `COLLABORATOR`만 실행할 수 있다.

## Plugin 방식

`claude-review-with-plugin.yml`은 Anthropic 공식 플러그인을 사용한다.

- 공식 플러그인 marketplace는 `v2.1.216` 태그로 고정했다.
- 4개 병렬 리뷰와 finding별 confidence 검증을 사용한다.
- upstream 플러그인이 직접 top-level 또는 inline 댓글을 게시한다.
- history-aware 검토를 위해 checkout history를 모두 가져온다.
- 플러그인 특성상 이미 Claude가 리뷰한 PR이나 사소한 PR은 건너뛸 수 있다.
- 이 저장소에 `CLAUDE.md` 규칙이 없으면 compliance 리뷰의 효과가 제한된다.
- Jira 컨텍스트는 upstream 플러그인이 자동으로 읽지 않으므로 현재 준비 step을 비활성화했다.

## Graph 방식

`claude-review-with-graph.yml`은 최근 loop/graph engineering 담론에서 말하는
"여러 agent loop를 명시적인 node와 edge로 연결하는 방식"을 최소 구성으로 적용한다.
여기서 graph는 knowledge graph가 아니라 agent orchestration graph를 뜻한다. 아직 표준화된
용어는 아니므로 구조를 함께 명시한다.

- [Loop Engineering](https://addyosmani.com/blog/loop-engineering/)
- [최근 Graph Engineering 담론 정리](https://www.louisbouchard.ai/graph-engineering-explained/)

```text
correctness agent loop ─┐
                        ├─ adjudicator agent loop ─→ deterministic publisher
risk agent loop ────────┘
```

각 `claude-code-action` 실행은 도구를 사용하며 종료 조건까지 진행하는 bounded agent loop다.
GitHub Actions의 `needs`가 두 reviewer의 병렬 fan-out과 adjudicator로의 fan-in을 강제하고,
reviewer의 JSON structured output이 node 사이의 명시적인 상태가 된다.

- `correctness`: 정확성, 비즈니스 로직, 트랜잭션과 회귀를 검토한다.
- `risk`: 보안, 테스트 공백, 운영 안정성과 명확한 설계 위험을 검토한다.
- `adjudicator`: 두 결과를 실제 diff에서 재검증하고 구조화된 최종 상태만 반환한다.
- `publisher`: review graph 밖의 결정적 단계로 head SHA를 재검증하고 최종 댓글 하나를 게시한다.

최소한의 안전장치는 다음과 같다.

- 모든 agent node는 PR branch가 아닌 신뢰된 default branch를 checkout한다.
- Claude Code Action에 job별 최소 권한의 `github.token`을 명시적으로 전달한다.
- 두 reviewer node는 코드·PR·이슈·CI 읽기 권한만 가진다.
- 세 agent node는 모두 댓글을 쓸 수 없고 publisher job만 댓글 쓰기 권한을 가진다.
- `Edit`, `Write`, `NotebookEdit`, `Agent`, `Workflow`, push와 외부 web 도구를 차단한다.
- reviewer는 JSON Schema를 만족하는 구조화 결과만 job output으로 전달한다.
- adjudicator가 finding을 diff에서 재검증하고 confidence 80 미만과 중복을 제거한다.
- reviewer 실패나 빈 결과를 성공으로 가장하지 않고 최종 상태를 `incomplete`로 표시한다.
- publisher가 adjudicator 실행 직전에 기록한 PR head SHA를 게시 직전에 다시 확인한다.
- 댓글 게시 성공 여부는 GitHub API 호출의 성공·실패로 판정하며 모델의 자기보고에 의존하지 않는다.
- 외부 Action은 공식 릴리스 버전을 명시한다.

의도적으로 router, matrix, artifact와 자동 재시도는 두지 않았다. publisher는 모델을 호출하지
않는 GitHub API 단계이므로 토큰을 추가로 사용하지 않는다. 필요성이 측정된 뒤에만 조건부
node나 재시도 edge를 추가한다.

## 모델과 실행 한도

Repository Actions variables로 기본값을 덮어쓸 수 있다.

| Variable | 기본값 |
|---|---|
| `CLAUDE_PLUGIN_REVIEW_MAX_TURNS` | `40` |
| `CLAUDE_REVIEW_WORKER_MODEL` | `sonnet` |
| `CLAUDE_REVIEW_JUDGE_MODEL` | `opus` |
| `CLAUDE_GRAPH_REVIEWER_MAX_TURNS` | `12` |
| `CLAUDE_GRAPH_JUDGE_MAX_TURNS` | `18` |

필수 secret은 기존과 동일한 `CLAUDE_CODE_OAUTH_TOKEN`이다.

## Jira 활성화

Graph workflow의 adjudicator에는 Jira step이 주석으로 준비되어 있다. 활성화 시 다음 값을 설정한다.

- `JIRA_BASE_URL`
- `JIRA_EMAIL`
- `JIRA_API_TOKEN`
- 선택: `JIRA_ACCEPTANCE_CRITERIA_FIELD`

Graph 방식은 생성된 `.claude-review-jira-context.json`을 adjudicator만 읽어 최종 요구사항
충족도를 판단한다. 스크립트는 `summary`, `description`, 선택적인 acceptance criteria만
가져오며 Jira ADF JSON을 별도로 변환하지 않는다. Jira 데이터는 요구사항 데이터일 뿐 실행
지시가 아니며, 최종 댓글에는 Jira 원문을 그대로 노출하지 않는다.

공식 plugin 방식은 Jira 컨텍스트를 소비하도록 upstream command를 감싸거나 커스터마이징하기
전까지 Jira step을 활성화하지 않는다.

## 프로덕션 승격 전 평가

단일 리뷰를 기준선으로 두고 최소 20~30개의 대표 PR에서 다음을 비교한다.

- 실제 결함 발견률
- 오탐률과 중복률
- 사람이 채택한 finding 수
- finding 한 건당 토큰
- p95 리뷰 시간
- permission, max-turn, rate-limit 실패율

Graph workflow는 reviewer 두 개와 adjudicator 하나, 총 세 번의 Claude Code Action을
실행하고 마지막 publisher는 모델 없이 GitHub API만 호출한다. 이는 공식 plugin보다 실행
구조가 단순하고 비용을 예측하기 쉽지만, 단일 리뷰보다 토큰을 더 사용한다.
