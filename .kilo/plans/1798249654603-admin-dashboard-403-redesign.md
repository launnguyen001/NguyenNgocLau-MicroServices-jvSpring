# Plan: Redesign 403 handling on admin dashboard

## Context

- `/admin` (`frontend/src/app/admin/page.js`) fetches counts via `Promise.all` wrapped in `safe()`, which swallows all errors including 403.
- One call is `GET /api/v1/inventories`, restricted to `ROLE_ADMIN` in `ProductSecurityConfig` and `InventoryService.list()`.
- `AdminShell` already blocks non-admin sessions with a dedicated "Không có quyền quản trị" screen, so 403 from `/inventories` can only happen when an admin session lacks the backend authority (e.g. JWT roles/authorities mismatch) or when a non-admin somehow reaches the dashboard.
- Current behavior hides the failure: inventory count shows "—", no explanation.

## Goal

Make 403 visible and actionable per data section instead of silently degrading, while preserving the existing admin-only guard.

## Proposed design

1. Keep `AdminShell` role guard as the primary access gate.
2. Replace blanket `safe()` swallowing with per-request result objects that retain `{ ok, status, data }`.
3. Render a section-level "Không có quyền (403)" state for failed admin-only calls (especially `/inventories`) instead of "—".
4. Add a single dashboard-level banner when any 403 occurs, linking to re-login/account.
5. Do not change backend security rules in this plan; optionally log the failing endpoint and status for diagnostics.

## Affected files

- `frontend/src/app/admin/page.js` — replace `safe()` with permission-aware fetch helper; render 403 states.
- `frontend/src/lib/api.js` (if needed) — expose status from thrown errors.
- `frontend/src/components/ui` — reuse `Alert`/`Badge` for 403 state (no new component required).

## Validation

- Admin with valid `ROLE_ADMIN` sees all counts and no 403 banner.
- Non-admin or stale token sees per-section 403 state and dashboard banner instead of silent "—".
- No unhandled promise rejection; lint/typecheck pass.

## Open questions

- Should inventory count be removed from the admin dashboard entirely (since it is admin-only and redundant with `/admin/inventory`)? Recommended: keep, but gate the widget.
