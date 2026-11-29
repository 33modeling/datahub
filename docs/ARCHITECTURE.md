# datahub 소프트웨어 설계

The Context Platform for your Data and AI Stack


### 실행과 구성

`build.gradle`, `datahub-web-react/index.html`, `datahub-web-react/.storybook/main.js`, `datahub-web-react/src/index.tsx`, `datahub-agent-context/src/datahub_agent_context/cli.py`, `datahub-web-react/src/alchemy-components/index.ts`, `datahub-web-react/src/conf/index.ts`, `docs-website/src/pages/index.js`

### 모듈 연결

| 호출 또는 재노출 모듈 | 참조하는 로컬 모듈 |
|---|---|
| `datahub-web-react/src/alchemy-components/index.ts` | `datahub-web-react/src/alchemy-components/theme/index.ts`, `datahub-web-react/src/alchemy-components/components/ActionsBar/index.ts`, `datahub-web-react/src/alchemy-components/components/Alert/index.ts`, `datahub-web-react/src/alchemy-components/components/AutoComplete/index.ts`, `datahub-web-react/src/alchemy-components/components/Avatar/index.ts`, `datahub-web-react/src/alchemy-components/components/Badge/index.ts`, `datahub-web-react/src/alchemy-components/components/BarChart/index.ts`, `datahub-web-react/src/alchemy-components/components/Button/index.ts`, `datahub-web-react/src/alchemy-components/components/ButtonTabs/index.ts` |

### 코드에서 찾을 수 있는 동작

| 구현 위치 | 함수 또는 타입 |
|---|---|
| `build.gradle` | `springModules`, `vendorJarSha256`, `f`, `actual`, `v` |
| `datahub-agent-context/src/datahub_agent_context/cli.py` | `agent`, `create`, `create_snowflake` |
| `docs-website/src/pages/index.js` | `Home` |

### 변경 검증

관련 검사는 `.github/scripts/pre-commit/tests/test_run_spotless.py`, `.github/scripts/release/test/test_check_hotfix_sync.py`, `.github/scripts/release/test/test_compute_preceding_tag.py`, `.github/scripts/release/test/test_create_linear_release_label.py`, `.github/scripts/release/test/test_notify_release_channel.py`, `.github/scripts/release/test/test_validate_inputs.py`, `.github/scripts/release/test/test_version_util.py`에서 확인할 수 있습니다.

### 관련 프로젝트 문서

`AGENTS.md`, `datahub-web-react/AGENTS.md`, `docs-website/AGENTS.md`, `docs/CONTRIBUTING.md`, `metadata-ingestion/AGENTS.md`, `docs/architecture/architecture.md`, `docs/design-reviews/2026-05-06-onnx-embedding-design-review.md`, `docs/dev-guides/semantic-search/ARCHITECTURE.md`, `docs/developers/java-sdk-v2-design.md`

### 적용 문서

- `AGENTS.md` (723행)
- `datahub-web-react/AGENTS.md` (194행)
- `docs-website/AGENTS.md` (71행)
- `docs/CONTRIBUTING.md` (84행)
- `metadata-ingestion/AGENTS.md` (170행)
- `metadata-models/docs/AGENTS.md` (33행)

### 테스트로 고정한 동작

- test_matching_projects_keeps_parent_and_child_projects (`.github/scripts/pre-commit/tests/test_run_spotless.py`)
- test_hook_generator_excludes_standalone_gradle_builds (`.github/scripts/pre-commit/tests/test_run_spotless.py`)
- test_compare_branches_encodes_slashes (`.github/scripts/release/test/test_check_hotfix_sync.py`)
- test_check_sync_returns_0_when_in_sync (`.github/scripts/release/test/test_check_hotfix_sync.py`)

검토 기준 커밋은 `d01082edf4804b43d4e5bb509e67d47bc39e934c`입니다.
