# AGENTS.md

Vendor-neutral entry point for AI coding agents working in this repository.

## Read these first

1. **`CLAUDE.md`** — the coding conventions and constraints for this repo. They are load-bearing; several
   of them (tenant isolation, injectable `Clock`, no Lombok, Flyway-only schema) are what the assignment
   is being graded on. Follow them exactly.
2. **`build.md`** — the authoritative, phase-by-phase build spec. Execute **one phase at a time, only when
   asked**. Each phase lists its migration, code, endpoints, required tests, and commit message.
3. **`Multi-tenant Notification Service.pdf`** — the original assignment brief.

If `CLAUDE.md` and `build.md` ever disagree, `build.md` wins on *what* to build and `CLAUDE.md` wins on
*how* to build it.

## Ground rules

- Do not start a phase that was not requested, and do not partially skip one. If a phase can't be
  completed as specified, stop and say why rather than diverging silently.
- Verify with the compiler and the test suite, not by inspection. `./mvnw test` requires Docker running.
- This project targets **Spring Boot 4.1**, which renamed several Boot 3 artifacts and moved to Jackson 3.
  See the gotchas section in `CLAUDE.md` before writing dependency or test-config code.
- Record every meaningful assumption in `README.md` as it is made. The brief grades documented
  assumptions explicitly, and reconstructing them at the end loses the reasoning.

## AI workflow used to build this project

Recorded here because the assignment asks for it.

**Tooling:** Claude Code (Opus 5) driving the implementation, with the human reviewing between phases.

**Process:**

1. **Requirement reading.** The PDF brief was read directly by the agent rather than summarised by hand,
   so the scoping decisions traced back to the source text.
2. **Architecture interrogation before code.** The agent surfaced the genuinely load-bearing decisions —
   datastore, dispatch mechanism, auth model, provider strategy, recipient ownership, rate-limit scope,
   template subsystem depth, and feature breadth — as explicit either/or choices with trade-offs. The
   human chose; the agent did not assume. Those answers are frozen in the "Architecture decisions
   (locked)" table in `build.md`.
3. **Plan-as-artifact.** Rather than generating the whole service in one pass, the plan was written to
   `build.md` as self-contained numbered phases. This keeps each unit of work reviewable, gives the git
   history meaningful per-phase commits, and means any phase can be executed cold in a fresh session
   without re-deriving context.
4. **Phase-gated execution.** The human triggers phases individually ("do phase 0"). The agent implements,
   compiles, tests, and commits that phase, then stops.
5. **Constraints as a checked-in file.** Conventions live in `CLAUDE.md` rather than in chat history, so
   they survive context loss and apply identically to every phase.

**Claude Code features used:** plan mode (architecture design and requirement clarification before any
edits), the task/todo tracker for phase progress, background bash execution for long Maven downloads,
and persistent project memory for the phase-gated working agreement.

**Skills:** no custom skills were authored for this project. The built-in Claude Code skill set was
available; the work was driven by `build.md` + `CLAUDE.md` as the instruction surface instead, since a
checked-in spec is reviewable by the grader in a way that a skill invocation is not.

**Where AI helped most:** boilerplate-heavy layers (entities, DTOs, mappers, migrations) and exhaustive
test enumeration around concurrency edge cases.

**Where human judgement was required:** every entry in the locked-decisions table — particularly scoping
rate limiting to one bucket per tenant rather than per tenant+channel, and cutting circuit breakers and
outbound webhooks to protect the 48-hour budget.
