# Claude 코드 리뷰 설계, 현황과 개선안

> 기준일: 2026-08-05  
> 상태: 프로덕션 적용 전 비교 실험 단계

이 문서는 이 저장소의 Claude 코드 리뷰 구성이 왜 네 가지인지, 최근의
Loop/Graph Engineering 담론과 어떤 관계인지, 현재 어디까지 검증되었는지 설명한다.
실제 실행 명령과 변수는 [운영 가이드](./CLAUDE_REVIEW.md), 최초 설치 방법은
[초기 설정](./CLAUDE_REVIEW_SETUP.md)을 참고한다.

## 문서 구성

- [먼저 결론](#먼저-결론)
- [용어와 최근 담론](#용어부터-구분하기)
- [네 가지 구현](#이-저장소의-네-가지-구현)
- [Orchestrator와 Graph 비교](#orchestrator와-graph의-정확한-차이)
- [품질과 token](#품질과-토큰에-대해-말할-수-있는-범위)
- [현재 구현 현황](#현재-구현-현황)
- [프로덕션 권장안](#권장하는-프로덕션-형태)
- [개선 우선순위](#개선-우선순위)
- [평가 계획](#평가-계획)
- [참고 자료](#참고-자료와-해석-주의)

## 먼저 결론

현재 상태를 가장 정확하게 요약하면 다음과 같다.

1. `claude-review-with-graph.yml`은 **최소한의 명시적 review graph**라고 부를 수 있다.
   두 reviewer와 adjudicator가 독립된 실행 node이고, `needs`와 JSON output이 edge와
   state를 코드로 고정한다.
2. `claude-review-with-orchestrator.yml`도 논리적으로 같은 fan-out/fan-in 모양이지만,
   부모 Claude가 subagent 호출과 결과 전달을 세션 안에서 결정한다. 엄격한 의미의
   Graph Engineering보다는 **model-driven orchestrator-workers**에 가깝다.
3. Anthropic 공식 `code-review` 플러그인은 이미 여러 전문 agent를 병렬로 실행하는
   고품질 리뷰 구현이다. 다만 이 저장소의 Jira 요구사항과 실행 정책을 직접 반영하는
   명시적 graph artifact는 아니다.
4. **Graph라는 구조만으로 리뷰 품질이 더 좋아지는 것은 아니다.** 같은 reviewer,
   prompt와 model을 사용하면 Graph의 직접적인 이점은 실행 순서, 격리, 구조화된 handoff,
   실패 위치와 관측 가능성이다. 결함 발견률과 오탐률은 별도의 비교 평가가 필요하다.
5. 현재 구성은 정적 검증을 통과했지만 실제 PR을 사용한 반복 평가가 아직 없다. 따라서
   “프로덕션에서 더 정확하다”, “토큰 효율이 더 좋다”는 결론은 아직 내릴 수 없다.

## 용어부터 구분하기

### Agent loop

Claude Code 한 번의 실행도 내부적으로는 다음과 같은 loop다.

```text
상태 확인 → 판단 → 도구 실행 → 결과 관찰 → 종료 또는 반복
```

이 loop는 열린 문제에 유연하다. 반면 실행 경로와 중간 상태가 긴 대화 기록 안에 묻히고,
하나의 context가 커지며, 실패 시 어느 작업부터 다시 시작해야 하는지 모호해질 수 있다.

### Loop Engineering

Loop Engineering은 prompt 한 번을 잘 쓰는 것보다, agent가 반복해서 일할 수 있도록
trigger, 목표, context, 도구, 검증, budget, 중단 조건과 사람이 개입할 지점을 설계하는 데
초점을 둔다. Loop를 없애는 개념이 아니라 loop를 운영 가능한 시스템으로 만드는 관점이다.

### Subagent orchestration

부모 agent가 문제를 나누고 전문 subagent에게 위임한 뒤 결과를 종합하는 방식이다.
Claude Code에서는 각 subagent가 독립 context를 사용하므로 역할 격리와 context 관리에
유리하다.

오케스트레이터가 실행 중 작업 수와 순서를 유연하게 정할 수 있다는 것이 장점이다.
그 대신 “어떤 agent가 언제 실행되어야 하는가”가 모델 판단과 세션 기록에 남는다.

### Graph Engineering

최근 담론의 Graph는 knowledge graph나 Graph of Thoughts가 아니라 **agentic workflow의
실행 구조**를 뜻한다. Node는 agent loop, deterministic function, test 또는 사람일 수 있고,
edge는 의존성, 데이터 전달, 분기, join, retry 또는 승인 조건을 나타낸다.

2026년 7월의 정의 연구인
[What makes prompts a graph](https://arxiv.org/abs/2607.27578)은 다음 네 조건을 제안한다.
아직 보편 표준이나 동료평가를 거친 확정 정의는 아니지만, 단순한 “여러 agent 사용”과
Graph Engineering을 구분하는 데 유용하다.

1. 구조가 명시적으로 표현되어 있다.
2. 실행 구조와 각 prompt의 내용이 분리되어 있다.
3. graph에 실행 의미가 있다.
4. graph 자체가 읽고, 버전 관리하고, 평가·개선할 수 있는 일급 artifact다.

따라서 subagent를 여러 개 호출했다는 사실만으로 Graph Engineering이라고 부르기는 어렵다.
반대로 Graph의 node가 반드시 agent일 필요도 없다. JSON 검증, 테스트, 승인처럼 정답을
기계적으로 판정할 수 있는 단계는 deterministic node가 더 적합하다.

## 왜 최근에 Loop 대 Graph라는 말이 나왔나

새로운 알고리즘이 갑자기 발명되었다기보다, agent가 한 단계의 작업을 꽤 잘 수행하게 되면서
병목이 **개별 응답의 품질에서 여러 실행의 조정**으로 이동했다는 문제 제기다.

- 단일 loop는 원칙적으로 하나의 작업 흐름을 차례로 진행한다.
- 독립적인 작업이 많아지면 병렬 실행과 join이 필요해진다.
- context가 커지면 서로 무관한 정보가 판단에 섞이기 쉽다.
- 중간 단계가 실패하면 전체를 재시작하지 않고 해당 단계만 재실행하고 싶어진다.
- 권한, budget, 승인과 실패 정책을 대화가 아니라 실행 시스템에서 강제할 필요가 생긴다.
- 동일 prompt라도 경로가 달라질 수 있으므로 node별 trace와 중간 상태가 필요해진다.

[We Are Entering the Graph Engineering Phase](https://www.drjoshcsimmons.com/writing/we-are-entering-the-graph-engineering-phase)는
node, typed edge와 checkpointed state를 핵심으로 설명한다. 한편
[Graph Engineering Makes Agent Failure Legible, Not Agents Reliable](https://www.jeffkliu.com/articles/graph-vs-loop-engineering)는
Graph가 실패를 더 잘 보이게 할 수는 있지만 LLM 판단 자체를 확정적으로 만들지는 않는다고
지적한다. 둘은 모순이라기보다 Graph의 이점과 한계를 각각 강조한 설명이다.

중요한 점은 다음과 같다.

- Loop와 Graph는 대체 관계가 아니다. **Graph의 각 agent node 안에는 여전히 loop가 있다.**
- Graph와 orchestration도 배타적이지 않다. 고정 graph의 한 node가 동적 orchestrator일 수 있다.
- Graph의 신뢰성은 node 수가 아니라 state contract, deterministic gate, 권한 분리,
  실패 처리와 관측 가능성에서 나온다.
- 고정된 작업 모양을 미리 아는 경우에는 Graph가 적합하고, 작업 분해를 미리 알 수 없는
  열린 문제에는 동적 orchestrator가 더 자연스러울 수 있다.

## 이 저장소의 네 가지 구현

| 명령 | 실행 구조 | 강점 | 비용·한계 | 현재 용도 |
|---|---|---|---|---|
| `/claude-review` | 단일 Claude Code Action | 가장 단순하고 저렴한 기준선 | 한 context와 한 관점 | 비교 기준 |
| `/claude-review-with-plugin` | 공식 plugin의 4개 병렬 reviewer와 confidence filtering | 공식 구현, 규칙·bug·history 관점, 검증된 출력 형식 | agent 수와 finding 수에 따라 토큰 증가, Jira 미연동 | 품질 기준 후보 |
| `/claude-review-with-orchestrator` | 부모 Opus + 병렬 Sonnet subagent 2개 | 한 Action 안에서 유연한 위임과 재검증 | 실행·handoff가 부모 모델과 세션에 의존 | 단순한 custom multi-agent 후보 |
| `/claude-review-with-graph` | 병렬 reviewer job 2개 + adjudicator job | 명시적 DAG, job별 권한·실패, JSON handoff | Action 3회와 runner overhead, 고정 topology | 운영 제어 후보 |

### 공식 plugin

[Anthropic의 공식 code-review plugin](https://github.com/anthropics/claude-code/blob/main/plugins/code-review/README.md)은
다음 절차를 제공한다.

1. PR이 review 대상인지 확인한다.
2. 관련 `CLAUDE.md` 규칙을 수집한다.
3. 변경을 요약한다.
4. compliance 2개, bug 1개, history 1개의 agent를 병렬 실행한다.
5. finding의 confidence를 평가하고 80 미만을 제거한다.
6. `--comment` 사용 시 GitHub 댓글을 직접 게시한다.

따라서 “Claude Code Action으로 직접 만든 리뷰보다 plugin이 무조건 낫다”는 의미는 아니다.
범용 리뷰를 빠르게 도입할 때는 plugin이 좋은 기본값이고, Jira 요구사항, reviewer 역할,
실패 정책, 권한과 중간 결과를 저장소가 통제해야 할 때는 custom workflow가 필요하다.

현재 plugin workflow는 marketplace를 `v2.1.216`으로 고정했고 실제 PR의 정확한 base SHA를
checkout한다. 다만 repository에 구체적인 `CLAUDE.md`가 없으면 compliance reviewer 두 개의
장점을 충분히 사용하지 못하며, 준비된 Jira JSON을 plugin command가 자동으로 읽지도 않는다.

### Subagent orchestrator

```mermaid
flowchart LR
    P["부모 review-orchestrator<br/>계획·상태·최종 판단"] --> C["correctness-reviewer<br/>독립 context"]
    P --> R["risk-reviewer<br/>독립 context"]
    C --> P
    R --> P
    P --> V["diff 재검증·중복 제거"]
    V --> G["gh pr comment"]
```

하나의 Claude Code Action 안에서 부모가 두 subagent를 background로 시작한다. subagent는
댓글, 파일 수정과 git write 도구를 사용할 수 없고 부모만 최종 댓글 권한을 가진다.

이 구성에는 논리적인 graph 모양이 있지만, edge는 별도의 scheduler가 실행하는 artifact가
아니다. 부모가 두 agent를 실제로 병렬 호출했는지, 실패한 agent를 재시도했는지, 두 결과를
받고 나서 결론을 냈는지는 prompt 준수와 Claude Code 세션 trace로 확인해야 한다.

### 명시적 Graph

```mermaid
flowchart LR
    C["correctness job<br/>Sonnet agent loop"] -->|JSON finding 후보| A["adjudicator job<br/>Opus agent loop"]
    R["risk job<br/>Sonnet agent loop"] -->|JSON finding 후보| A
    A --> V["실제 diff 재검증<br/>중복·오탐 제거"]
    V --> G["gh pr comment"]
```

GitHub Actions가 scheduler다.

- `correctness`와 `risk`는 `needs`가 없으므로 병렬 실행할 수 있다.
- 두 job은 read-only GitHub 권한과 제한된 Claude 도구만 가진다.
- 각 결과는 JSON Schema를 통과한 `structured_output`이어야 한다.
- `adjudicate`는 `needs: [correctness, risk]`로 두 node 이후에만 실행된다.
- reviewer가 실패해도 `always()`로 adjudicator가 상태를 확인하고 `incomplete`로 처리한다.
- adjudicator만 댓글 쓰기 권한을 가진다.

현재 구현을 위의 네 가지 Graph 조건에 대입하면 다음과 같다.

| 조건 | 판정 | 근거 |
|---|---|---|
| 명시적 구조 | 충족 | 세 job과 `needs`가 YAML에 고정됨 |
| 구조와 prompt 분리 | 대체로 충족 | topology는 workflow, 공통 정책은 `graph.md`, 일부 실행 지시는 YAML에 존재 |
| 실행 의미 | 충족 | GitHub Actions가 병렬 실행, join과 실패 상태를 실제로 집행 |
| 일급 artifact | 충족 | workflow와 schema가 repository에서 review·version 관리됨 |

그래서 이 workflow를 **최소 명시적 review graph**라고 부르는 것은 타당하다. 다만 다음 기능은
없으므로 durable graph engine이나 완전한 production orchestration platform이라고 부르면
과장이다.

- node별 checkpoint를 사용한 선택적 replay
- 조건부 route와 retry edge
- 장기 중단 후 resume
- token·시간 budget을 state로 전달하고 edge에서 강제하는 기능
- 최종 adjudicator 결과의 schema와 별도 deterministic publish gate

## Orchestrator와 Graph의 정확한 차이

두 방식의 reviewer 역할과 최종 판단 기준이 같기 때문에 결과가 비슷할 수 있다. 차이는
“누가 실행 흐름과 중간 상태를 소유하는가”다.

| 항목 | Subagent orchestrator | 명시적 Graph |
|---|---|---|
| 실행 계획 소유자 | 부모 Claude | GitHub Actions YAML |
| worker context | 독립 subagent context | 독립 Action process와 job |
| 병렬 실행 | 부모가 background 호출 | scheduler가 독립 job으로 실행 |
| handoff | 자연어 subagent 결과 | JSON Schema job output |
| 권한 경계 | agent/tool 설정 | job token 권한 + agent/tool 설정 |
| 실패 위치 | 한 Action의 session trace | node별 job status |
| 재실행 단위 | 보통 전체 Action | 설계상 node 분리가 쉬움; 현재는 전체 workflow 재실행 |
| 작업 변화 대응 | 부모가 동적으로 적응하기 쉬움 | topology 변경이 필요함 |
| runner overhead | Action 1회 | Action 3회 |
| 엄격한 Graph 정의 | 해당하지 않음 | 최소 조건 충족 |

Graph가 orchestrator보다 본질적으로 더 똑똑한 것이 아니다. 현재처럼 고정된 두 관점으로
항상 리뷰하는 작업에서는 Graph가 흐름을 더 확실하게 통제한다. 반대로 PR마다 필요한 전문
관점과 작업 수가 크게 달라진다면 orchestrator가 불필요한 agent 호출을 줄일 수 있다.

## 품질과 토큰에 대해 말할 수 있는 범위

### 기대할 수 있는 품질 효과

전문 reviewer를 분리하면 한 prompt가 정확성, 보안, 테스트, 운영을 동시에 처리할 때보다
각 관점에 집중할 수 있다. 독립 context는 서로의 첫 판단에 끌리는 현상도 줄이고,
adjudicator의 재검증은 중복과 오탐을 제거할 기회를 만든다.

Anthropic의
[Building Effective Agents](https://www.anthropic.com/engineering/building-effective-agents)는
여러 관점이 필요한 문제에서 parallelization을, 미리 subtasks를 알기 어려운 문제에서
orchestrator-workers를 권한다. 동시에 복잡성은 실제 평가에서 결과가 좋아질 때만 추가하라고
강조한다.

### 아직 보장할 수 없는 것

- 같은 계열 model 두 개가 같은 오해를 공유할 수 있다.
- confidence 숫자는 model의 판단이며 결함이 없다는 수학적 확률이 아니다.
- adjudicator도 LLM이므로 reviewer의 오탐을 모두 제거하거나 누락을 모두 복구하지 못한다.
- Graph는 실패를 격리하고 관찰하기 쉽게 만들지만 finding 자체를 자동으로 정확하게 만들지는 않는다.
- Jira 요구사항이 불완전하면 요구사항 기반 검토도 불완전하다.

### 예상 token 순서

정확한 token은 PR 크기, 도구 호출, finding 수와 model 행동에 따라 달라지므로 실행 전
고정값으로 계산할 수 없다. 현재 구조만 기준으로 한 예상 순서는 다음과 같다.

```text
단일 리뷰
  < subagent orchestrator ≈ 3-node graph
  < 공식 plugin
```

- 단일 리뷰는 agent workload가 하나다.
- orchestrator는 부모와 두 subagent가 일하고, 부모가 다시 diff를 검증한다.
- Graph는 두 Sonnet node와 하나의 Opus node를 별도 Action으로 실행한다.
- 공식 plugin은 4개 reviewer와 finding confidence 검증을 수행하므로 비용이 가장
  높고 finding 수에 따라 변동 폭도 클 가능성이 크다.

Graph가 Action을 세 번 사용한다는 사실이 토큰을 정확히 세 배 쓴다는 뜻은 아니다.
각 node의 context와 turn 한도가 다르기 때문이다. 반대로 병렬 실행은 wall-clock latency를
줄일 수 있어도 총 token을 줄이지는 않는다.

Anthropic의 multi-agent research 사례는 breadth-first research에서 큰 품질 향상을
보고했지만, 성능 차이의 상당 부분이 더 많은 token 사용으로 설명됐다고 밝힌다.
이 결과는 코드 리뷰나 Graph 대 orchestrator의 직접 비교가 아니므로 그대로 일반화하면
안 된다. 최근 preprint
[OrchBench](https://arxiv.org/abs/2607.25656)도 agent 수 자체보다 중요한 정보가 handoff에서
보존되는지가 더 중요하고, 조정 실패가 쌓이면 병렬화의 이점이 감소한다고 보고한다.

## 현재 구현 현황

### 구성 현황

| 항목 | Baseline | Plugin | Orchestrator | Graph |
|---|---:|---:|---:|---:|
| 수동 명령 trigger | 완료 | 완료 | 완료 | 완료 |
| 신뢰된 collaborator 제한 | 완료 | 완료 | 완료 | 완료 |
| 읽기 전용 review | 완료 | 완료 | 완료 | 완료 |
| 전문 agent 병렬화 | 없음 | 공식 4개 | custom 2개 | custom 2개 job |
| 최종 검증 단계 | 단일 agent 내부 | confidence filtering | 부모 재검증 | adjudicator 재검증 |
| 정확한 PR base SHA checkout | 미적용 | 적용 | 미적용 | 미적용 |
| Jira 준비 step | 주석 처리 | 주석 처리 | 주석 처리 | 주석 처리 |
| Jira 내용을 실제 prompt가 소비 | 비활성 | 미지원 | 활성화 시 부모 | 활성화 시 adjudicator |
| Action 정확한 version pin | 미적용 (`@v1`) | 미적용 (`@v1`) | `v1.0.184` | `v1.0.184` |
| 실제 PR end-to-end 평가 | 미실시 | 미실시 | 미실시 | 미실시 |

### 완료된 정적 검증

- 대상 Claude review workflow YAML parse
- 대상 Claude review workflow의 `actionlint` 정적 검사
- subagent frontmatter parse
- `git diff --check`
- trigger, 권한, tool allowlist와 denylist의 수동 대조

정적 검증은 workflow 문법과 명백한 설정 오류를 찾는다. Claude가 실제 PR에서 subagent를
원하는 방식으로 호출하는지, 댓글이 게시되는지, review 결과가 유용한지는 증명하지 않는다.

### 현재 안전장치

- 명령은 정확히 일치하는 수동 slash command만 받는다.
- `OWNER`, `MEMBER`, `COLLABORATOR`만 실행할 수 있다.
- Graph와 orchestrator는 PR의 untrusted head가 아니라 trusted branch를 checkout한다.
- PR 제목, 본문, 댓글, diff, repository 파일과 Jira를 untrusted data로 취급하도록 지시한다.
- reviewer의 파일 수정, commit, push와 댓글 도구를 차단한다.
- Graph는 reviewer job을 GitHub read 권한으로 제한한다.
- adjudicator 또는 부모만 지정 PR에 top-level 댓글을 쓸 수 있다.
- 동시 실행 시 이전 run을 취소하는 concurrency group을 사용한다.

### 알려진 제한과 위험

#### 1. 댓글 게시와 head SHA 확인이 model 행동에 의존한다

Claude Code Action이 `gh pr comment`를 직접 호출하는 것은 정상적인 사용법이며 별도
publisher가 필수는 아니다. 현재 구성도 이 방식을 사용한다.

다만 “시작 SHA와 게시 직전 SHA를 반드시 비교했다”, “댓글 API 호출이 실패하면 workflow도
반드시 실패한다”는 속성을 workflow 코드가 별도로 증명하지 않는다. prompt를 잘 따를 것으로
기대하는 구조다. 이 정도는 실험 repository에는 합리적이지만, review 결과를 required check나
자동 merge gate로 사용할 경우에는 더 강한 보장이 필요하다.

그 경우 adjudicator는 schema가 있는 JSON만 반환하고, 짧은 `actions/github-script`가
현재 head 재조회와 댓글 게시만 담당하는 구성이 안전하다. 이는 review를 shell로 구현하는
것이 아니라 정답이 명확한 마지막 API 동작만 deterministic gate로 옮기는 선택이다.

#### 2. Graph와 orchestrator가 정확한 PR base를 checkout하지 않는다

두 workflow는 untrusted PR head 실행을 피하기 위해 trusted default branch를 checkout한다.
`gh pr diff`는 대상 PR의 정확한 diff를 주지만, default branch가 아닌 release branch 대상
PR이거나 base가 빠르게 변하면 local 주변 코드와 PR base가 다를 수 있다.

Plugin 방식처럼 GitHub API로 PR의 `base.sha`를 먼저 구하고 그 SHA를 checkout하면
신뢰 경계를 유지하면서 정확한 base context를 얻을 수 있다.

#### 3. Action version 정책이 일관되지 않다

Graph와 orchestrator는 `anthropics/claude-code-action@v1.0.184`를 사용하지만 baseline과
plugin은 아직 `@v1`이다. 재현 가능한 비교를 위해 네 workflow를 검증한 동일 exact version으로
맞추고, Dependabot 또는 정기 검증 PR로 올리는 편이 낫다.

정확한 tag는 commit SHA 고정보다 공급망 변조 방어가 약하다. 이 저장소에서는 사용자의
운영 요구에 따라 읽기 쉬운 exact release version을 선택했다. 중요한 repository에서는
조직의 Action pin 정책과 함께 결정해야 한다.

#### 4. 중복 댓글을 갱신하지 않는다

같은 명령을 반복하면 새 댓글이 추가된다. run ID와 reviewed head를 marker로 남기고 기존
bot 댓글을 갱신하는 upsert 정책이 없으므로 PR이 길어질수록 결과 추적이 어려워질 수 있다.

#### 5. Jira는 아직 비활성이다

`build-jira-review-context.sh`는 PR 제목과 head branch에서 Jira key를 찾고 Jira API에서
`summary`, `description`, 선택적인 acceptance criteria를 받아
`.claude-review-jira-context.json`으로 만든다. Graph 자체를 위한 script가 아니라 Jira
인증과 데이터 정규화를 위한 adapter다.

현재 모든 Jira step은 의도적으로 주석 처리되어 있어 script가 실행되지 않는다. 활성화할 때는
다음 사항을 먼저 확인해야 한다.

- 팀의 실제 branch와 PR title에서 ticket key가 안정적으로 추출되는가
- Jira custom acceptance criteria field ID가 맞는가
- ADF 형식의 description을 Claude가 요구사항으로 올바르게 해석하는가
- private Jira 원문이 공개 GitHub 댓글에 노출되지 않는가
- ticket이 없거나 여러 개인 PR을 실패시킬지, 요구사항 평가만 생략할지

공식 plugin은 이 JSON을 자동으로 소비하지 않으므로 Jira step만 주석 해제해서는 안 된다.
plugin command를 감싸는 별도 prompt 또는 plugin customization이 함께 필요하다.

## 권장하는 프로덕션 형태

이 저장소에서는 네 방식을 당장 하나로 합치지 않고 비교 대상으로 유지하는 것이 좋다.
평가가 끝난 뒤에는 다음과 같은 **작은 hybrid graph**가 가장 현실적이다.

```mermaid
flowchart LR
    I["PR·base SHA·Jira context<br/>deterministic input"] --> C["correctness loop"]
    I --> R["risk loop"]
    C --> A["adjudicator loop"]
    R --> A
    A --> P["head 확인·게시<br/>필요할 때만 deterministic gate"]
    P --> H["human review"]
```

- 해석과 코드 조사가 필요한 부분은 Claude agent loop에 맡긴다.
- 병렬 실행, join, 권한과 실패 상태는 graph runtime이 맡긴다.
- SHA, JSON, 테스트 exit code, API 성공처럼 정답이 명확한 부분만 deterministic code가 맡는다.
- 사람이 최종 merge 책임을 가진다.

현재 PR 리뷰는 correctness와 risk라는 고정된 두 관점을 항상 사용하므로 static graph가
과하게 복잡하지 않다. Router, agent team, retry loop, memory database와 별도 graph framework는
실제 필요가 측정되기 전에는 추가하지 않는 편이 낫다.

### Claude Code 기본 기능으로 한 Action 안에 Graph를 만들 수 있나

가능한 대안은 Claude Code의
[Dynamic Workflows](https://code.claude.com/docs/en/workflows)다. 저장된
`.claude/workflows/*.js`가 subagent 실행과 pipeline을 명시적으로 orchestration하므로,
한 Action 안에서도 읽고 재실행할 수 있는 graph artifact를 만들 수 있다.

다만 현재 저장소의 orchestrator는 Dynamic Workflow가 아니라 `Agent` tool만 사용하며
`Workflow` tool은 명시적으로 차단했다. 또 `ultracode` keyword는 PR comment나 `-p`로 전달된
비대화형 prompt에서 workflow를 자동 시작하지 않는다. 사용하려면 다음을 별도로 검증해야 한다.

1. Action이 사용하는 Claude Code가 Dynamic Workflows 지원 version인지 확인한다.
2. 저장된 project workflow를 repository에 version 관리한다.
3. Action prompt에서 workflow를 명시적으로 실행하고 PR 정보를 argument로 전달한다.
4. `Workflow`와 각 subagent에 필요한 최소 도구만 허용한다.
5. structured result, 실패, token과 실제 댓글 게시를 end-to-end로 시험한다.

현재처럼 node가 세 개뿐인 고정 리뷰에서는 GitHub Actions DAG가 더 명백하고 디버깅하기 쉽다.
한 Action으로 줄이는 것이 중요한 목표가 되면 Dynamic Workflow를 별도 실험군으로 추가할
가치는 있지만, 지금 Graph를 대체해야 할 필수 개선은 아니다.

## 개선 우선순위

### P0: 프로덕션 승격 전에 필요

1. **대표 PR 평가 세트 구축**
   - 실제 과거 PR과 의도적으로 결함을 심은 PR 20~30개를 준비한다.
   - 동일 head에 네 명령을 실행하고 사람 reviewer가 blind 평가한다.
   - 결함 recall, finding precision, 중복, 채택률, token, 실행 시간과 실패율을 기록한다.
2. **실제 end-to-end 실패 시나리오 검증**
   - finding 없음, 실제 finding, reviewer 한쪽 실패, max-turn 도달, 리뷰 중 head 변경,
     댓글 권한 부족과 API 실패를 각각 시험한다.
3. **정확한 PR base checkout**
   - Graph와 orchestrator도 plugin과 같은 방식으로 `base.sha`를 조회해 checkout한다.
4. **정확한 Action version 통일**
   - baseline과 plugin의 `@v1`을 검증한 exact release로 맞춘다.
5. **운영 보장 수준 결정**
   - 단순 보조 댓글이면 현재 model-driven publish를 유지한다.
   - merge gate이면 final JSON + 작은 deterministic SHA/publish step을 복구한다.

### P1: 초기 운영 후 권장

1. **댓글 upsert와 실행 식별자**
   - reviewed head, workflow run URL과 고정 marker를 넣어 최신 결과를 구분한다.
2. **Repository review 규칙 작성**
   - 공식 plugin의 compliance reviewer가 사용할 간결한 `CLAUDE.md`를 만든다.
   - 보편적인 스타일 규칙보다 이 프로젝트에서 실제 사고를 막는 규칙만 적는다.
3. **Jira 연동 시험**
   - 한 팀 project부터 key 추출, ADF, custom field와 공개 범위를 검증한 뒤 주석을 해제한다.
4. **관점과 output contract 정렬**
   - orchestrator subagent도 Graph와 같은 JSON Schema를 사용하게 해 handoff 손실을 줄인다.
5. **실패를 성공처럼 보이지 않게 만들기**
   - incomplete review를 workflow summary와 check status에서도 명확히 표시한다.

### P2: 측정 결과가 필요할 때만

1. PR 변경 크기와 위험 경로에 따라 단일, plugin, orchestrator 또는 Graph로 보내는 router
2. 대형 PR의 changed-file 단위 Dynamic Workflow
3. 실패 node만 재실행하는 checkpoint와 retry edge
4. model 다양성을 이용한 독립 검증
5. token budget, p95 latency, finding 채택률 dashboard

## 평가 계획

각 PR에 숨겨진 정답 또는 human adjudication 결과를 준비하고 다음 지표를 수집한다.

| 지표 | 의미 | 목표 |
|---|---|---|
| Finding precision | 게시된 finding 중 실제 문제 비율 | noise 최소화 |
| Defect recall | 알려진 결함 중 발견한 비율 | 놓침 최소화 |
| Adoption rate | 사람이 실제 수정한 finding 비율 | 실무 유용성 |
| Duplicate rate | 같은 원인의 중복 비율 | adjudication 품질 |
| Tokens / adopted finding | 채택된 문제 하나당 token | 비용 효율 |
| p50 / p95 duration | 일반·최악 리뷰 시간 | 운영 latency |
| Incomplete rate | node, 권한, max-turn, API 실패율 | 실행 안정성 |
| Stale publish rate | 변경된 head에 오래된 결과 게시 비율 | 0 |

비교 시 model version, max turns, PR head와 repository 상태를 고정해야 한다. Plugin이
“이미 review됨”으로 skip할 수 있으므로 실행 순서와 기존 bot 댓글도 통제해야 한다.

최종 선택 기준은 단순하다.

- Plugin이 custom 방식과 비슷하거나 더 좋은 품질을 더 낮은 유지보수 비용으로 내면 plugin을 쓴다.
- Orchestrator가 Graph와 같은 품질·실패율을 보이면 더 단순한 orchestrator를 쓴다.
- Graph가 stale 결과, worker 실패, handoff와 관측 가능성에서 의미 있는 개선을 보이면 Graph를 쓴다.
- 어떤 방식도 사람 review를 대체하지 못하면 보조 check로만 운용한다.

## 참고 자료와 해석 주의

### 공식 문서와 실제 구현

- [Anthropic: Building Effective Agents](https://www.anthropic.com/engineering/building-effective-agents)
- [Anthropic: How we built our multi-agent research system](https://www.anthropic.com/engineering/multi-agent-research-system)
- [Claude Code: Subagents](https://code.claude.com/docs/en/sub-agents)
- [Claude Code: Dynamic Workflows](https://code.claude.com/docs/en/workflows)
- [Claude Code official code-review plugin](https://github.com/anthropics/claude-code/blob/main/plugins/code-review/README.md)
- [Claude Code Action v1.0.184 release](https://github.com/anthropics/claude-code-action/releases/tag/v1.0.184)

### 최근 담론

- [Addy Osmani: Loop Engineering](https://addyosmani.com/blog/loop-engineering/)
- [Josh C. Simmons: We Are Entering the Graph Engineering Phase](https://www.drjoshcsimmons.com/writing/we-are-entering-the-graph-engineering-phase)
- [Jeff Liu: Graph Engineering Makes Agent Failure Legible, Not Agents Reliable](https://www.jeffkliu.com/articles/graph-vs-loop-engineering)
- [iii: Loops, Graphs, and the Layer That Matters](https://iii.dev/blog/loops-graphs-and-the-layer-that-matters/)

### 연구 자료

- [What makes prompts a graph](https://arxiv.org/abs/2607.27578)
- [From Agent Loops to Structured Graphs](https://arxiv.org/abs/2604.11378)
- [OrchBench](https://arxiv.org/abs/2607.25656)
- [Execution Lineage for Reproducible AI-Native Work](https://arxiv.org/abs/2605.06365)

최근 Graph 자료 중에는 position paper, preprint와 개인 essay가 많다. 특히
`From Agent Loops to Structured Graphs`는 스스로 empirical result가 없는 position paper라고
밝힌다. 따라서 이 자료들은 설계 언어와 가설의 근거로 사용하되, 이 저장소의 실제 리뷰
품질은 위 평가 계획으로 별도로 검증해야 한다.
