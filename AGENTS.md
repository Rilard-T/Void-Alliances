# Agent rules

- Keep `PROJECT_STATUS.md` at repository root up to date.
- After each large task or batch of changes, before the final answer, update `PROJECT_STATUS.md`: current commit hash, completed items, checks run (tests/build), items needing device visual check, and open backlog.
- Do not split source `.kt` files into `.chunks`.
- Do not break `ServerTransport`, `GameServer`, or `LocalAuthoritativeServer` contracts.
- Preserve backward compatibility of `@Serializable` models with defaults.
