import type { QrMode, QrRestaurant, TableQrEntry } from "../../types/tableQr";
import BranchQrPrintDialog from "./BranchQrPrintDialog";
import RoomQrPrintDialog from "./RoomQrPrintDialog";
import SingleTableQrDialog from "./SingleTableQrDialog";

interface Props {
  title?: string;
  mode: QrMode;
  entries: TableQrEntry[];
  excludedCount?: number;
  roomName?: string;
  unavailable: string;
  restaurant: QrRestaurant;
  branchName: string;
  onNotice?: (message: string) => void;
  onClose: () => void;
}

export default function TableQrDialog({
  title,
  mode,
  entries,
  excludedCount,
  roomName,
  unavailable,
  restaurant,
  branchName,
  onNotice,
  onClose,
}: Props) {
  if (mode === "table") {
    return (
      <SingleTableQrDialog
        title={title}
        entry={entries[0]}
        unavailable={unavailable}
        restaurant={restaurant}
        branchName={branchName}
        onNotice={onNotice}
        onClose={onClose}
      />
    );
  }
  if (mode === "room") {
    return (
      <RoomQrPrintDialog
        title={title}
        roomName={roomName}
        entries={entries}
        excludedCount={excludedCount}
        unavailable={unavailable}
        restaurant={restaurant}
        branchName={branchName}
        onNotice={onNotice}
        onClose={onClose}
      />
    );
  }
  return (
    <BranchQrPrintDialog
      title={title}
      entries={entries}
      excludedCount={excludedCount}
      unavailable={unavailable}
      restaurant={restaurant}
      branchName={branchName}
      onNotice={onNotice}
      onClose={onClose}
    />
  );
}
