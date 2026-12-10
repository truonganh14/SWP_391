import axios from "axios";

import { apiClient } from "@/services/api";

export interface CustomerOnlinePaymentRequest {
  restaurantId: string;
  branchId: string;
  tableId: string;
}

export interface CustomerOnlinePaymentInfo {
  paymentId?: string;
  paymentSuccess?: boolean;
  amount: number;
  accountNo: string;
  accountName: string;
  acqId: string;
  bankCode: string;
  addInfo: string;
  qrCode?: string;
  qrData?: string;
}

export interface VietQrPaymentQr {
  qrImage: string;
  qrData?: string;
  paymentInfo: CustomerOnlinePaymentInfo;
}

type ApiRecord = Record<string, unknown>;

const isRecord = (value: unknown): value is ApiRecord => (
  typeof value === "object" && value !== null
);

const nestedRecord = (record: ApiRecord, key: string) => {
  const value = record[key];
  return isRecord(value) ? value : undefined;
};

const unwrapData = (payload: unknown) => {
  let current = payload;

  for (let index = 0; index < 4; index += 1) {
    if (!isRecord(current) || !isRecord(current.data)) break;
    current = current.data;
  }

  return current;
};

const toText = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
    if (typeof value === "number") return String(value);
  }
  return "";
};

const toNumber = (...values: unknown[]) => {
  for (const value of values) {
    if (typeof value === "number" && Number.isFinite(value)) return value;
    if (typeof value === "string") {
      const parsed = Number(value.replace(/[^0-9.-]/g, ""));
      if (Number.isFinite(parsed)) return parsed;
    }
  }
  return 0;
};

const normalizePaymentInfo = (payload: unknown): CustomerOnlinePaymentInfo => {
  const data = unwrapData(payload);
  const dataRecord = isRecord(data) ? data : {};
  const paymentRecord = (
    nestedRecord(dataRecord, "payment") ??
    nestedRecord(dataRecord, "paymentInfo") ??
    nestedRecord(dataRecord, "transaction") ??
    nestedRecord(dataRecord, "vietQr") ??
    dataRecord
  );
  const bankAccountRecord = (
    nestedRecord(dataRecord, "bankAccount") ??
    nestedRecord(dataRecord, "bank") ??
    nestedRecord(paymentRecord, "bankAccount") ??
    nestedRecord(paymentRecord, "bank") ??
    {}
  );

  return {
    paymentId: toText(paymentRecord.id, paymentRecord._id),
    paymentSuccess: paymentRecord.paymentSuccess === true,
    amount: toNumber(paymentRecord.amount, paymentRecord.totalAmount, paymentRecord.total, dataRecord.amount),
    accountNo: toText(
      paymentRecord.accountNo,
      paymentRecord.accountNumber,
      paymentRecord.bankAccountNo,
      paymentRecord.bankAccountNumber,
      bankAccountRecord.accountNo,
      bankAccountRecord.accountNumber,
      bankAccountRecord.bankAccountNo,
      bankAccountRecord.bankAccountNumber,
    ),
    accountName: toText(
      paymentRecord.accountName,
      paymentRecord.bankAccountName,
      paymentRecord.beneficiaryName,
      bankAccountRecord.accountName,
      bankAccountRecord.bankAccountName,
      bankAccountRecord.beneficiaryName,
    ),
    acqId: toText(
      paymentRecord.acqId,
      paymentRecord.bin,
      paymentRecord.bankBin,
      paymentRecord.bankId,
      bankAccountRecord.acqId,
      bankAccountRecord.bin,
      bankAccountRecord.bankBin,
      bankAccountRecord.bankPin,
      bankAccountRecord.bankId,
    ),
    bankCode: toText(
      paymentRecord.bankCode,
      paymentRecord.bankName,
      paymentRecord.acqId,
      paymentRecord.bin,
      paymentRecord.bankBin,
      paymentRecord.bankId,
      bankAccountRecord.bankCode,
      bankAccountRecord.bankName,
      bankAccountRecord.bankPin,
      bankAccountRecord.acqId,
      bankAccountRecord.bin,
      bankAccountRecord.bankBin,
      bankAccountRecord.bankId,
    ),
    addInfo: toText(
      paymentRecord.addInfo,
      paymentRecord.onlineBankingDescription,
      paymentRecord.content,
      paymentRecord.description,
      paymentRecord.transferContent,
      paymentRecord.orderCode,
      paymentRecord.paymentCode,
    ),
    qrCode: toText(dataRecord.qrUrl, paymentRecord.qrCode, paymentRecord.qrImage, paymentRecord.qrUrl, paymentRecord.qrDataURL),
    qrData: toText(paymentRecord.qrData, paymentRecord.paymentUrl, paymentRecord.qrContent),
  };
};

const isImageSource = (value: string) => (
  value.startsWith("http://") ||
  value.startsWith("https://") ||
  value.startsWith("data:image/")
);

const getVietQrImageUrl = (paymentInfo: CustomerOnlinePaymentInfo) => {
  const bankId = paymentInfo.acqId || paymentInfo.bankCode;
  if (!bankId || !paymentInfo.accountNo) return "";

  const params = new URLSearchParams();
  if (paymentInfo.amount > 0) params.set("amount", String(Math.round(paymentInfo.amount)));
  if (paymentInfo.addInfo) params.set("addInfo", paymentInfo.addInfo);
  if (paymentInfo.accountName) params.set("accountName", paymentInfo.accountName);

  const query = params.toString();
  return "https://img.vietqr.io/image/" + encodeURIComponent(bankId) + "-" + encodeURIComponent(paymentInfo.accountNo) + "-compact2.png" + (query ? "?" + query : "");
};

export const createCustomerOnlinePayment = async (
  payload: CustomerOnlinePaymentRequest,
): Promise<CustomerOnlinePaymentInfo> => {
  const response = await apiClient.post<unknown>("/customer/payment/pay-online", payload);
  return normalizePaymentInfo(response.data);
};

type CustomerPaymentStatus = { paymentSuccess: boolean; amount: number; lastFailure?: string };

const getCustomerPaymentStatus = async (paymentId: string, signal: AbortSignal) => {
  const response = await apiClient.get<{
    data: CustomerPaymentStatus;
  }>("/customer/checkout/" + encodeURIComponent(paymentId), { signal });
  return response.data.data;
};

export async function pollCustomerPayment(
  paymentId: string,
  signal: AbortSignal,
  onStatus: (status: CustomerPaymentStatus) => void,
) {
  while (!signal.aborted) {
    let status: CustomerPaymentStatus | undefined;
    try {
      status = await getCustomerPaymentStatus(paymentId, signal);
    } catch {
      // Lỗi mạng tạm thời. Thử lại nếu khách vẫn đang xem QR.
    }
    if (signal.aborted) return;
    if (status) {
      onStatus(status);
      if (status.paymentSuccess) return;
    }
    await new Promise<void>(resolve => setTimeout(resolve, 4000));
  }
}

export const createVietQrPaymentQr = async (
  paymentInfo: CustomerOnlinePaymentInfo,
): Promise<VietQrPaymentQr> => {
  if (paymentInfo.qrCode && isImageSource(paymentInfo.qrCode)) {
    return { qrImage: paymentInfo.qrCode, qrData: paymentInfo.qrData, paymentInfo };
  }

  if (paymentInfo.qrData && isImageSource(paymentInfo.qrData)) {
    return { qrImage: paymentInfo.qrData, qrData: paymentInfo.qrCode, paymentInfo };
  }

  const bankId = paymentInfo.acqId || paymentInfo.bankCode;
  const fallbackImage = getVietQrImageUrl(paymentInfo);

  if (bankId && paymentInfo.accountNo) {
    try {
      const response = await axios.post<{
        data?: {
          qrCode?: string;
          qrData?: string;
          qrDataURL?: string;
        };
      }>("https://api.vietqr.io/v2/generate", {
        accountNo: paymentInfo.accountNo,
        accountName: paymentInfo.accountName,
        acqId: bankId,
        amount: Math.round(paymentInfo.amount),
        addInfo: paymentInfo.addInfo,
        format: "text",
        template: "compact2",
      });

      const generatedQrCode = response.data.data?.qrCode || "";
      const qrImage = response.data.data?.qrDataURL || (isImageSource(generatedQrCode) ? generatedQrCode : "");
      const qrData = response.data.data?.qrData || generatedQrCode || paymentInfo.qrData;

      if (qrImage) return { qrImage, qrData, paymentInfo };
    } catch (error) {
      console.warn("Failed to generate VietQR via API", error);
    }
  }

  if (fallbackImage) return { qrImage: fallbackImage, qrData: paymentInfo.qrData || paymentInfo.qrCode, paymentInfo };

  throw new Error("Payment response did not include enough VietQR information");
};
