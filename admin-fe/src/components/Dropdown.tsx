import { useEffect, useId, useLayoutEffect, useRef, useState } from "react";
import type { KeyboardEvent as ReactKeyboardEvent, ReactNode } from "react";

interface Props {
  label: string;
  trigger: ReactNode;
  children: (close: () => void) => ReactNode;
  variant?: string;
  menu?: boolean;
}

function focusableMenuItems(panel: HTMLElement | null): HTMLButtonElement[] {
  if (!panel) return [];
  return Array.from(panel.querySelectorAll<HTMLButtonElement>('button:not(:disabled), [role="menuitem"]:not([aria-disabled="true"])'));
}

export default function Dropdown({ label, trigger, children, variant = "", menu = false }: Props) {
  const [open, setOpen] = useState(false);
  const [flipUp, setFlipUp] = useState(false);
  const wrapper = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const panel = useRef<HTMLElement>(null);
  const openFocusTarget = useRef<"first" | "last" | null>(null);
  const id = useId();

  useLayoutEffect(() => {
    if (!open || !panel.current || !button.current) {
      setFlipUp(false);
      return;
    }
    const triggerRect = button.current.getBoundingClientRect();
    const panelRect = panel.current.getBoundingClientRect();
    const spaceBelow = window.innerHeight - triggerRect.bottom;
    const spaceAbove = triggerRect.top;
    setFlipUp(spaceBelow < panelRect.height + 12 && spaceAbove > spaceBelow);
  }, [open]);

  useEffect(() => {
    if (!open) return;

    if (menu && openFocusTarget.current) {
      const items = focusableMenuItems(panel.current);
      const target = openFocusTarget.current === "last" ? items[items.length - 1] : items[0];
      target?.focus();
      openFocusTarget.current = null;
    }

    const dismissOutside = (event: PointerEvent | FocusEvent) => {
      if (event.target instanceof Node && !wrapper.current?.contains(event.target)) {
        setOpen(false);
      }
    };
    const dismissOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape" && !event.defaultPrevented) {
        event.preventDefault();
        setOpen(false);
        button.current?.focus();
      }
    };
    document.addEventListener("pointerdown", dismissOutside);
    document.addEventListener("focusin", dismissOutside);
    document.addEventListener("keydown", dismissOnEscape);
    return () => {
      document.removeEventListener("pointerdown", dismissOutside);
      document.removeEventListener("focusin", dismissOutside);
      document.removeEventListener("keydown", dismissOnEscape);
    };
  }, [open, menu]);

  function handleTriggerKeyDown(event: ReactKeyboardEvent<HTMLButtonElement>) {
    if (!menu) return;
    if (event.key === "ArrowDown") {
      event.preventDefault();
      openFocusTarget.current = "first";
      setOpen(true);
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      openFocusTarget.current = "last";
      setOpen(true);
    }
  }

  function handlePanelKeyDown(event: ReactKeyboardEvent<HTMLElement>) {
    if (!menu) return;
    const items = focusableMenuItems(panel.current);
    if (!items.length) return;
    const currentIndex = items.indexOf(document.activeElement as HTMLButtonElement);
    if (event.key === "ArrowDown") {
      event.preventDefault();
      items[(currentIndex + 1 + items.length) % items.length]?.focus();
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      items[(currentIndex - 1 + items.length) % items.length]?.focus();
    } else if (event.key === "Home") {
      event.preventDefault();
      items[0]?.focus();
    } else if (event.key === "End") {
      event.preventDefault();
      items[items.length - 1]?.focus();
    } else if (event.key === "Tab") {
      setOpen(false);
    }
  }

  return (
    <div className={`dropdown ${variant}`} ref={wrapper}>
      <button
        ref={button}
        type="button"
        className="dropdown-trigger"
        aria-label={label}
        aria-haspopup={menu ? "menu" : undefined}
        aria-expanded={open}
        aria-controls={open ? id : undefined}
        onKeyDown={handleTriggerKeyDown}
        onClick={() => {
          openFocusTarget.current = null;
          setOpen(!open);
        }}
      >
        {trigger}
      </button>
      {open && (
        <section
          ref={panel}
          className={`dropdown-panel${flipUp ? " dropdown-panel-up" : ""}`}
          id={id}
          role={menu ? "menu" : undefined}
          aria-label={label}
          onKeyDown={handlePanelKeyDown}
        >
          {children(() => {
            setOpen(false);
            if (menu) button.current?.focus();
          })}
        </section>
      )}
    </div>
  );
}
