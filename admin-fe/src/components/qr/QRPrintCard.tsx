import type { QrMode, QrPrintSettings, QrRestaurant, TableQrEntry } from "../../types/tableQr";

interface Props {
  entry: TableQrEntry;
  pngDataUrl: string;
  restaurant: QrRestaurant;
  branchName: string;
  settings: QrPrintSettings;
  mode: QrMode;
  forPrint?: boolean;
}

export default function QRPrintCard({
  entry, pngDataUrl, restaurant, branchName, settings, mode, forPrint = false,
}: Props) {
  const hasValidLogo = Boolean(restaurant.logoLink && /^https?:\/\//i.test(restaurant.logoLink));
  const sizeClass = forPrint ? "" : ` table-qr-size-${settings.qrSize}`;

  return (
    <article className={`table-qr-card${sizeClass}`}>
      {settings.showLogo && (
        <div className="table-qr-brand-row">
          {hasValidLogo && (
            <img
              className="table-qr-logo"
              src={restaurant.logoLink!}
              alt=""
              referrerPolicy="no-referrer"
              onError={(event) => { event.currentTarget.hidden = true; }}
            />
          )}
          <span className="table-qr-wordmark">DineAura</span>
        </div>
      )}
      {settings.showRestaurantName && restaurant.name && (
        <strong className="table-qr-restaurant">{restaurant.name}</strong>
      )}
      {settings.showBranchName && (
        <span className="table-qr-sub">Chi nhánh {branchName}</span>
      )}
      {settings.showRoomName && (
        <span className="table-qr-sub">Khu vực {entry.room.name}</span>
      )}
      <div className="table-qr-frame">
        <img
          className="table-qr-image"
          src={pngDataUrl}
          alt={`Mã QR của ${entry.table.name}`}
          width={768}
          height={768}
        />
      </div>
      <strong className="table-qr-table-name">{entry.table.name}</strong>
      {settings.showCapacity && entry.table.capacity != null && (
        <span className="table-qr-capacity">Sức chứa: {entry.table.capacity} người</span>
      )}
      {settings.showUrl && (
        <span className="table-qr-card-url">{entry.url}</span>
      )}
      {settings.showInstruction && (
        <>
          <span className="table-qr-instruction">Quét mã QR để xem thực đơn và đặt món tại bàn.</span>
          {mode === "table" && (
            <span className="table-qr-instruction-sub">Xin vui lòng giữ nguyên mã QR tại bàn.</span>
          )}
        </>
      )}
    </article>
  );
}
