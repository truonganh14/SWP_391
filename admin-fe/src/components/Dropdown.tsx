import { useCallback, useEffect, useId, useLayoutEffect, useRef, useState } from "react";
import type { CSSProperties, KeyboardEvent as ReactKeyboardEvent, ReactNode } from "react";
import { createPortal } from "react-dom";

interface Props {
  label: string;
  trigger: ReactNode;
  children: (close: () => void) => ReactNode;
  variant?: string;
  menu?: boolean;
  portal?: boolean;
}

function focusableMenuItems(panel: HTMLElement | null): HTMLButtonElement[] {
  if (!panel) return [];
  return Array.from(panel.querySelectorAll<HTMLButtonElement>('button:not(:disabled), [role="menuitem"]:not([aria-disabled="true"])'));
}

export default function Dropdown({ label, trigger, children, variant = "", menu = false, portal = false }: Props) {
  const [open, setOpen] = useState(false);
  const [flipUp, setFlipUp] = useState(false);
  const [portalStyle, setPortalStyle] = useState<CSSProperties>();
  const wrapper = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const panel = useRef<HTMLElement>(null);
  const openFocusTarget = useRef<"first" | "last" | null>(null);
  const id = useId();

  const updatePosition = useCallback(() => {
    if (!panel.current || !button.current) return;
    const triggerRect = button.current.getBoundingClientRect();
    const panelRect = panel.current.getBoundingClientRect();
    const gap = 8;
    const margin = 8;
    const spaceBelow = window.innerHeight - triggerRect.bottom;
    const spaceAbove = triggerRect.top;
    const shouldFlipUp = spaceBelow < panelRect.height + gap + margin && spaceAbove > spaceBelow;
    setFlipUp(shouldFlipUp);

    if (portal) {
      const outOfView =
        triggerRect.bottom < 0
        || triggerRect.top > window.innerHeight
        || triggerRect.right < 0
        || triggerRect.left > window.innerWidth;
      if (outOfView) {
        setOpen(false);
        return;
      }

      const maxLeft = Math.max(margin, window.innerWidth - panelRect.width - margin);
      const left = Math.min(Math.max(margin, triggerRect.right - panelRect.width), maxLeft);
      const rawTop = shouldFlipUp
        ? triggerRect.top - panelRect.height - gap
        : triggerRect.bottom + gap;
      const maxTop = Math.max(margin, window.innerHeight - panelRect.height - margin);
      const top = Math.min(Math.max(margin, rawTop), maxTop);

      setPortalStyle({
        position: "fixed",
        top: `${Math.round(top)}px`,
        left: `${Math.round(left)}px`,
        right: "auto",
        bottom: "auto",
        maxHeight: `${Math.max(120, window.innerHeight - margin * 2)}px`,
      });
    }
  }, [portal]);

  useLayoutEffect(() => {
    if (!open) {
      setFlipUp(false);
      setPortalStyle(undefined);
      return;
    }
    updatePosition();
  }, [open, updatePosition]);

  useEffect(() => {
    if (!open) return;

    if (menu && openFocusTarget.current) {
      const items = focusableMenuItems(panel.current);
      const target = openFocusTarget.current === "last" ? items[items.length - 1] : items[0];
      target?.focus();
      openFocusTarget.current = null;
    }

    const dismissOutside = (event: PointerEvent | FocusEvent) => {
      const target = event.target;
      if (
        target instanceof Node
        && !wrapper.current?.contains(target)
        && !panel.current?.contains(target)
      ) {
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

    if (portal) {
      const handleViewportChange = () => updatePosition();
      window.addEventListener("resize", handleViewportChange);
      window.addEventListener("scroll", handleViewportChange, true);
      return () => {
        document.removeEventListener("pointerdown", dismissOutside);
        document.removeEventListener("focusin", dismissOutside);
        document.removeEventListener("keydown", dismissOnEscape);
        window.removeEventListener("resize", handleViewportChange);
        window.removeEventListener("scroll", handleViewportChange, true);
      };
    }

    return () => {
      document.removeEventListener("pointerdown", dismissOutside);
      document.removeEventListener("focusin", dismissOutside);
      document.removeEventListener("keydown", dismissOnEscape);
    };
  }, [open, menu, portal, updatePosition]);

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

  const panelNode = open ? (
    <section
      ref={panel}
      className={[
        "dropdown-panel",
        portal && variant ? `${variant}-panel` : "",
        portal ? "dropdown-panel-portal" : "",
        flipUp ? "dropdown-panel-up" : "",
      ]
        .filter(Boolean)
        .join(" ")}
      style={portal ? portalStyle : undefined}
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
  ) : null;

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
      {panelNode && (portal && typeof document !== "undefined" ? createPortal(panelNode, document.body) : panelNode)}
    </div>
  );
}
