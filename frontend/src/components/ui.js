"use client";

import { useEffect, useId, useState } from "react";
import { statusMeta, pageNumbers } from "@/lib/format";
import Icon from "@/components/icons";
import { NanoHudBanner } from "@/components/nano-loading";

export function cn(...values) {
  return values.filter(Boolean).join(" ");
}

const VARIANTS = {
  primary: "btn-primary",
  secondary: "btn-secondary",
  ghost: "btn-ghost",
  danger: "btn-danger",
  dark: "btn-dark",
  light: "btn-outline-light",
};

const SIZES = {
  sm: "btn-sm",
  md: "",
  lg: "btn-lg",
};

function SearchableSelect({ id, value, options = [], onChange, placeholder, disabled }) {
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const selected = options.find((option) => option.value === value);
  const visible = options.filter((option) =>
    option.label.toLowerCase().includes(query.trim().toLowerCase()),
  ).slice(0, 30);

  useEffect(() => {
    setQuery(selected?.label || "");
  }, [selected?.label, value]);

  return (
    <div className="relative">
      <Input
        id={id}
        value={query}
        disabled={disabled}
        placeholder={placeholder || "Tìm sản phẩm theo tên hoặc mã…"}
        autoComplete="off"
        role="combobox"
        aria-expanded={open}
        aria-controls={`${id}-options`}
        onFocus={() => setOpen(true)}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
          if (value) onChange("");
        }}
        onKeyDown={(event) => {
          if (event.key === "Escape") setOpen(false);
          if (event.key === "Enter" && visible.length) {
            event.preventDefault();
            onChange(visible[0].value);
            setQuery(visible[0].label);
            setOpen(false);
          }
        }}
      />
      {open && !disabled && (
        <div id={`${id}-options`} role="listbox" className="absolute z-20 mt-1 max-h-60 w-full overflow-auto rounded-xl border border-slate-200 bg-white p-1 shadow-xl">
          {visible.length ? visible.map((option) => (
            <button
              key={option.value}
              type="button"
              role="option"
              aria-selected={option.value === value}
              onMouseDown={(event) => event.preventDefault()}
              onClick={() => {
                onChange(option.value);
                setQuery(option.label);
                setOpen(false);
              }}
              className={cn("block w-full rounded-lg px-3 py-2 text-left text-sm hover:bg-brand-50", option.value === value && "bg-brand-50 text-brand-800")}
            >
              {option.label}
            </button>
          )) : <div className="px-3 py-2 text-sm text-slate-500">Không tìm thấy sản phẩm phù hợp.</div>}
        </div>
      )}
      {open && <button type="button" aria-label="Đóng danh sách sản phẩm" className="fixed inset-0 z-10 cursor-default" onClick={() => setOpen(false)} />}
    </div>
  );
}

export function buttonClass(variant = "primary", size = "md", className = "") {
  return cn("btn", VARIANTS[variant] || VARIANTS.primary, SIZES[size], className);
}

export function Button({
  variant = "primary",
  size = "md",
  loading = false,
  className = "",
  children,
  disabled,
  ...props
}) {
  return (
    <button
      className={buttonClass(variant, size, className)}
      disabled={disabled || loading}
      {...props}
    >
      {loading && <Spinner size={16} />}
      {children}
    </button>
  );
}

const TONES = {
  green: "bg-emerald-50 text-emerald-700 ring-emerald-600/20",
  amber: "bg-amber-50 text-amber-700 ring-amber-600/20",
  red: "bg-rose-50 text-rose-700 ring-rose-600/20",
  blue: "bg-sky-50 text-sky-700 ring-sky-600/20",
  violet: "bg-violet-50 text-violet-700 ring-violet-600/20",
  slate: "bg-slate-100 text-slate-600 ring-slate-500/15",
};

export function Badge({ children, tone = "slate", dot = false, className = "" }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset",
        TONES[tone] || TONES.slate,
        className,
      )}
    >
      {dot && <span className="h-1.5 w-1.5 rounded-full bg-current" />}
      {children}
    </span>
  );
}

export function StatusBadge({ status, dot = true }) {
  const meta = statusMeta(status);
  return (
    <Badge tone={meta.tone} dot={dot}>
      {meta.label}
    </Badge>
  );
}

export function Card({ className = "", children, ...props }) {
  return (
    <div className={cn("card", className)} {...props}>
      {children}
    </div>
  );
}

export function PageHeader({ eyebrow, title, description, actions, className = "" }) {
  return (
    <div
      className={cn(
        "flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between",
        className,
      )}
    >
      <div>
        {eyebrow && (
          <div className="mb-1.5 text-xs font-bold uppercase tracking-[0.16em] text-brand-700">
            {eyebrow}
          </div>
        )}
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
          {title}
        </h1>
        {description && (
          <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-500">
            {description}
          </p>
        )}
      </div>
      {actions && <div className="flex shrink-0 flex-wrap gap-2">{actions}</div>}
    </div>
  );
}

export function SectionHeading({ title, description, actions, icon, className = "" }) {
  return (
    <div
      className={cn(
        "flex flex-wrap items-start justify-between gap-3",
        className,
      )}
    >
      <div className="flex items-start gap-3">
        {icon && (
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
            <Icon name={icon} size={20} />
          </div>
        )}
        <div>
          <h2 className="text-lg font-bold text-slate-900">{title}</h2>
          {description && (
            <p className="mt-0.5 text-sm leading-6 text-slate-500">
              {description}
            </p>
          )}
        </div>
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </div>
  );
}

export function Field({
  label,
  htmlFor,
  help,
  error,
  required,
  children,
  className = "",
}) {
  return (
    <div className={className}>
      {label && (
        <label className="label" htmlFor={htmlFor}>
          {label}
          {required && <span className="ml-0.5 text-rose-500">*</span>}
        </label>
      )}
      {children}
      {help && !error && <div className="field-help">{help}</div>}
      {error && <div className="field-error">{error}</div>}
    </div>
  );
}

export function Input({ className = "", ...props }) {
  return <input className={cn("input", className)} {...props} />;
}

export function Select({ className = "", children, ...props }) {
  return (
    <select className={cn("select", className)} {...props}>
      {children}
    </select>
  );
}

export function Textarea({ className = "", ...props }) {
  return <textarea className={cn("textarea", className)} {...props} />;
}

export function Checkbox({ label, description, className = "", ...props }) {
  return (
    <label
      className={cn(
        "flex cursor-pointer items-start gap-3 rounded-xl border border-slate-200 bg-white px-3.5 py-3 text-sm transition hover:border-slate-300",
        className,
      )}
    >
      <input
        type="checkbox"
        className="mt-0.5 h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
        {...props}
      />
      <span>
        <span className="block font-medium text-slate-700">{label}</span>
        {description && (
          <span className="mt-0.5 block text-xs leading-5 text-slate-500">
            {description}
          </span>
        )}
      </span>
    </label>
  );
}

const ALERT_TONES = {
  info: {
    wrap: "border-sky-200 bg-sky-50 text-sky-900",
    icon: "text-sky-600",
    name: "info",
  },
  success: {
    wrap: "border-emerald-200 bg-emerald-50 text-emerald-900",
    icon: "text-emerald-600",
    name: "check",
  },
  warning: {
    wrap: "border-amber-200 bg-amber-50 text-amber-900",
    icon: "text-amber-600",
    name: "alert",
  },
  danger: {
    wrap: "border-rose-200 bg-rose-50 text-rose-900",
    icon: "text-rose-600",
    name: "alert",
  },
};

export function Alert({ tone = "info", title, children, className = "", onClose }) {
  const config = ALERT_TONES[tone] || ALERT_TONES.info;
  return (
    <div
      className={cn(
        "flex gap-3 rounded-xl border px-4 py-3 text-sm",
        config.wrap,
        className,
      )}
      role={tone === "danger" ? "alert" : "status"}
    >
      <Icon name={config.name} size={18} className={cn("mt-0.5 shrink-0", config.icon)} />
      <div className="min-w-0 flex-1">
        {title && <div className="font-semibold">{title}</div>}
        {children && <div className={cn("leading-6", title && "mt-0.5")}>{children}</div>}
      </div>
      {onClose && (
        <button
          type="button"
          onClick={onClose}
          className="shrink-0 rounded-md p-1 opacity-70 hover:bg-black/5 hover:opacity-100"
          aria-label="Đóng thông báo"
        >
          <Icon name="close" size={16} />
        </button>
      )}
    </div>
  );
}

export function Spinner({ size = 20, className = "" }) {
  return (
    <svg
      className={cn("animate-spin", className)}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
    >
      <circle
        cx="12"
        cy="12"
        r="9"
        stroke="currentColor"
        strokeWidth="3"
        className="opacity-20"
      />
      <path
        d="M21 12a9 9 0 0 0-9-9"
        stroke="currentColor"
        strokeWidth="3"
        strokeLinecap="round"
      />
    </svg>
  );
}

export function LoadingPanel({ label = "Đang tải dữ liệu…", rows = 4 }) {
  return (
    <div className="space-y-3" aria-busy="true" aria-label={label}>
      <NanoHudBanner label={label} compact />
      <div className="space-y-2.5">
        {Array.from({ length: rows }).map((_, index) => (
          <div
            key={index}
            className="nano-skeleton h-12 w-full"
            style={{ opacity: Math.max(0.45, 1 - index * 0.1) }}
          />
        ))}
      </div>
    </div>
  );
}

export function EmptyState({ icon = "box", title, description, action }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-slate-50/60 px-6 py-12 text-center">
      <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-white text-slate-400 shadow-sm ring-1 ring-slate-200">
        <Icon name={icon} size={24} />
      </div>
      <h3 className="text-base font-semibold text-slate-900">{title}</h3>
      {description && (
        <p className="mt-1 max-w-md text-sm leading-6 text-slate-500">
          {description}
        </p>
      )}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function Avatar({ name, src, size = 36, className = "" }) {
  const text = (name || "?")
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
  return src ? (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={src}
      alt={name || "Ảnh đại diện"}
      width={size}
      height={size}
      className={cn("shrink-0 rounded-full object-cover", className)}
    />
  ) : (
    <span
      style={{ width: size, height: size, fontSize: Math.max(11, size / 2.8) }}
      className={cn(
        "inline-flex shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-brand-500 to-teal-700 font-bold text-white",
        className,
      )}
    >
      {text || "?"}
    </span>
  );
}

export function Modal({
  open,
  onClose,
  title,
  description,
  children,
  footer,
  size = "md",
}) {
  const titleId = useId();

  useEffect(() => {
    if (!open) return;
    const handleKey = (event) => {
      if (event.key === "Escape") onClose?.();
    };
    document.addEventListener("keydown", handleKey);
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", handleKey);
      document.body.style.overflow = previous;
    };
  }, [open, onClose]);

  if (!open) return null;

  const widths = {
    sm: "max-w-md",
    md: "max-w-xl",
    lg: "max-w-2xl",
    xl: "max-w-4xl",
  };

  return (
    <div className="fixed inset-0 z-[80] flex items-end justify-center p-3 sm:items-center sm:p-6">
      <button
        type="button"
        className="absolute inset-0 cursor-default bg-slate-950/55 backdrop-blur-sm"
        onClick={onClose}
        aria-label="Đóng hộp thoại"
        tabIndex={-1}
      />
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className={cn(
          "relative flex max-h-[92vh] w-full flex-col overflow-hidden rounded-2xl bg-white shadow-2xl ring-1 ring-slate-900/5",
          widths[size] || widths.md,
        )}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-100 px-5 py-4">
          <div>
            <h2 id={titleId} className="text-lg font-bold text-slate-900">
              {title}
            </h2>
            {description && (
              <p className="mt-1 text-sm leading-6 text-slate-500">
                {description}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-700"
            aria-label="Đóng"
          >
            <Icon name="close" size={18} />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-5">{children}</div>
        {footer && (
          <div className="flex flex-wrap items-center justify-end gap-2 border-t border-slate-100 bg-slate-50/70 px-5 py-4">
            {footer}
          </div>
        )}
      </div>
    </div>
  );
}

function defaultValue(field, values) {
  if (field.type === "hidden") {
    return values?.[field.name] ?? field.defaultValue ?? null;
  }
  if (field.type === "checkbox") return Boolean(values?.[field.name]);
  if (values?.[field.name] === undefined || values?.[field.name] === null) {
    return field.defaultValue ?? "";
  }
  return values[field.name];
}

export function EntityFormModal({
  open,
  onClose,
  title,
  description,
  fields = [],
  initialValues = {},
  onSubmit,
  submitLabel = "Lưu",
  size = "md",
  children,
}) {
  const [values, setValues] = useState({});
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const formId = useId();

  useEffect(() => {
    if (!open) return;
    const next = {};
    fields.forEach((field) => {
      next[field.name] = defaultValue(field, initialValues);
    });
    setValues(next);
    setError("");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, JSON.stringify(initialValues)]);

  const update = (name, value) => {
    setValues((current) => ({ ...current, [name]: value }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSaving(true);
    setError("");
    try {
      await onSubmit(values);
      onClose?.();
    } catch (err) {
      setError(err?.message || "Không lưu được dữ liệu.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={saving ? undefined : onClose}
      title={title}
      description={description}
      size={size}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button type="submit" form={formId} loading={saving}>
            {submitLabel}
          </Button>
        </>
      }
    >
      <form id={formId} onSubmit={handleSubmit} className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        {fields.map((field) => {
          const value = values[field.name] ?? "";
          const inputId = `${formId}-${field.name}`;
          if (field.type === "hidden") return null;
          if (field.type === "checkbox") {
            return (
              <Checkbox
                key={field.name}
                id={inputId}
                label={field.label}
                description={field.help}
                checked={Boolean(value)}
                onChange={(event) => update(field.name, event.target.checked)}
                disabled={field.disabled}
              />
            );
          }

          return (
            <Field
              key={field.name}
              label={field.label}
              htmlFor={inputId}
              help={field.help}
              required={field.required}
              className={field.fullWidth ? "sm:col-span-2" : ""}
            >
              {field.type === "textarea" ? (
                <Textarea
                  id={inputId}
                  value={value}
                  onChange={(event) => update(field.name, event.target.value)}
                  placeholder={field.placeholder}
                  required={field.required}
                  rows={field.rows || 4}
                  disabled={field.disabled}
                />
              ) : field.type === "search-select" ? (
                <SearchableSelect
                  id={inputId}
                  value={value}
                  options={(field.options || []).map((option) => typeof option === "object" ? option : { value: option, label: option })}
                  onChange={(next) => update(field.name, next)}
                  placeholder={field.placeholder}
                  disabled={field.disabled}
                />
              ) : field.type === "select" ? (
                <Select
                  id={inputId}
                  value={value}
                  onChange={(event) => update(field.name, event.target.value)}
                  required={field.required}
                  disabled={field.disabled}
                >
                  <option value="">{field.placeholder || "— Chọn —"}</option>
                  {(field.options || []).map((option) => {
                    const normalized =
                      typeof option === "object"
                        ? option
                        : { value: option, label: option };
                    return (
                      <option key={normalized.value} value={normalized.value}>
                        {normalized.label}
                      </option>
                    );
                  })}
                </Select>
              ) : (
                <Input
                  id={inputId}
                  type={field.type || "text"}
                  value={value}
                  onChange={(event) => update(field.name, event.target.value)}
                  placeholder={field.placeholder}
                  required={field.required}
                  min={field.min}
                  max={field.max}
                  step={field.step}
                  disabled={field.disabled}
                  autoComplete={field.autoComplete}
                />
              )}
            </Field>
          );
        })}
        {typeof children === "function" ? children({ values, update }) : children}
      </form>
    </Modal>
  );
}

export function ConfirmModal({
  open,
  onClose,
  onConfirm,
  title = "Xác nhận thao tác",
  description,
  confirmLabel = "Xác nhận",
  tone = "danger",
  loading = false,
}) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (open) setError("");
  }, [open]);

  const handleConfirm = async () => {
    setBusy(true);
    setError("");
    try {
      await onConfirm();
      onClose?.();
    } catch (err) {
      setError(err?.message || "Thao tác thất bại.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={busy || loading ? undefined : onClose}
      title={title}
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy || loading}>
            Hủy
          </Button>
          <Button
            variant={tone}
            onClick={handleConfirm}
            loading={busy || loading}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      {error && <Alert tone="danger" className="mb-3">{error}</Alert>}
      <p className="text-sm leading-6 text-slate-600">{description}</p>
    </Modal>
  );
}

export function Pagination({ page = 0, totalPages = 0, onPageChange, className = "" }) {
  if (totalPages <= 1) return null;
  const pages = pageNumbers(page, totalPages);
  return (
    <div className={cn("flex flex-wrap items-center justify-between gap-3", className)}>
      <div className="text-xs text-slate-500">
        Trang <span className="font-semibold text-slate-700">{page + 1}</span> / {totalPages}
      </div>
      <div className="flex items-center gap-1">
        <button
          type="button"
          className="btn btn-secondary btn-sm px-2.5"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          aria-label="Trang trước"
        >
          <Icon name="arrowLeft" size={15} />
        </button>
        {pages.map((index) => (
          <button
            key={index}
            type="button"
            onClick={() => onPageChange(index)}
            className={cn(
              "btn btn-sm min-w-8 px-2.5",
              index === page
                ? "bg-slate-900 text-white"
                : "border border-slate-200 bg-white text-slate-600 hover:bg-slate-50",
            )}
          >
            {index + 1}
          </button>
        ))}
        <button
          type="button"
          className="btn btn-secondary btn-sm px-2.5"
          disabled={page >= totalPages - 1}
          onClick={() => onPageChange(page + 1)}
          aria-label="Trang sau"
        >
          <Icon name="arrowRight" size={15} />
        </button>
      </div>
    </div>
  );
}

export function StatCard({ label, value, icon = "box", trend, tone = "brand" }) {
  const tones = {
    brand: "bg-brand-50 text-brand-700",
    sky: "bg-sky-50 text-sky-700",
    amber: "bg-amber-50 text-amber-700",
    violet: "bg-violet-50 text-violet-700",
    rose: "bg-rose-50 text-rose-700",
  };
  return (
    <Card className="p-5">
      <div className="flex items-start justify-between gap-3">
        <div>
          <div className="text-sm font-medium text-slate-500">{label}</div>
          <div className="mt-2 text-3xl font-bold tracking-tight text-slate-900">
            {value}
          </div>
          {trend && <div className="mt-1 text-xs text-slate-500">{trend}</div>}
        </div>
        <div
          className={cn(
            "flex h-11 w-11 items-center justify-center rounded-xl",
            tones[tone] || tones.brand,
          )}
        >
          <Icon name={icon} size={22} />
        </div>
      </div>
    </Card>
  );
}
