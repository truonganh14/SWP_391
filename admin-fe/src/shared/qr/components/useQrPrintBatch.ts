import { useEffect, useMemo, useRef, useState } from "react";
import { generateTableQrBatch } from "@/features/tables/qr/tableQrService";
import type { QrGeneratedItem, TableQrEntry } from "@/features/tables/qr/types";

export function useQrPrintBatch(entries: TableQrEntry[], unavailable: string) {
  const [items, setItems] = useState<QrGeneratedItem[]>();
  const [retrying, setRetrying] = useState(false);
  const [omitted, setOmitted] = useState<Set<string>>(() => new Set());
  const batch = useRef<AbortController>(null);

  useEffect(() => {
    setItems(undefined);
    setRetrying(false);
    setOmitted(new Set());
    if (unavailable || !entries.length) return;

    const controller = new AbortController();
    batch.current = controller;
    void generateTableQrBatch(entries, () => controller.signal.aborted).then((generated) => {
      if (!controller.signal.aborted) setItems(generated);
    });
    return () => {
      controller.abort();
      batch.current = null;
    };
  }, [entries, unavailable]);

  const readyItems = useMemo(() => (items ?? []).filter((item) => item.status === "ready"), [items]);
  const failedItems = useMemo(() => (items ?? []).filter((item) => item.status === "error"), [items]);
  const selectedReadyItems = useMemo(
    () => readyItems.filter((item) => !omitted.has(item.entry.table.id)),
    [readyItems, omitted],
  );

  function chooseItems(group: QrGeneratedItem[], checked: boolean) {
    setOmitted((previous) => {
      const next = new Set(previous);
      for (const item of group) {
        if (item.status !== "ready") continue;
        if (checked) next.delete(item.entry.table.id);
        else next.add(item.entry.table.id);
      }
      return next;
    });
  }

  function selectAll(checked: boolean) {
    setOmitted(new Set(checked ? [] : readyItems.map((item) => item.entry.table.id)));
  }

  async function retryFailed() {
    const controller = batch.current;
    if (!controller || !failedItems.length || retrying) return;
    setRetrying(true);
    try {
      const generated = await generateTableQrBatch(failedItems.map((item) => item.entry), () => controller.signal.aborted);
      if (controller.signal.aborted) return;
      const refreshed = new Map(generated.map((item) => [item.entry.table.id, item]));
      setItems((previous) => previous?.map((item) => refreshed.get(item.entry.table.id) ?? item));
    } finally {
      if (!controller.signal.aborted) setRetrying(false);
    }
  }

  return { items, retrying, omitted, readyItems, failedItems, selectedReadyItems, chooseItems, selectAll, retryFailed };
}
