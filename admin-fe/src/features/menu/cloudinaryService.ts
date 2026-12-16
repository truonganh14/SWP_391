export const MAX_IMAGE_FILE_SIZE_BYTES = 5 * 1024 * 1024;
export const MAX_MENU_IMAGES = 5;
export const ALLOWED_IMAGE_MIME_TYPES = [
  "image/jpeg",
  "image/png",
  "image/webp",
  "image/gif",
] as const;

export interface CloudinaryConfig {
  cloudName: string;
  uploadPreset: string;
}

export interface CloudinaryUploadResult {
  secureUrl: string;
  publicId: string;
  width?: number;
  height?: number;
  bytes?: number;
}

export class CloudinaryUploadError extends Error {
  status?: number;

  constructor(message: string, status?: number) {
    super(message);
    this.name = "CloudinaryUploadError";
    this.status = status;
  }
}

export function getCloudinaryConfig(): CloudinaryConfig {
  const cloudName = String(import.meta.env.VITE_CLOUDINARY_CLOUD_NAME ?? "").trim();
  const uploadPreset = String(import.meta.env.VITE_CLOUDINARY_UPLOAD_PRESET ?? "").trim();
  return { cloudName, uploadPreset };
}

export function isCloudinaryConfigured(config: CloudinaryConfig = getCloudinaryConfig()): boolean {
  return Boolean(config.cloudName && config.uploadPreset);
}

export function validateImageFile(
  file: Pick<File, "name" | "type" | "size">,
): string | null {
  if (!file.type || !(ALLOWED_IMAGE_MIME_TYPES as readonly string[]).includes(file.type)) {
    return `Tệp "${file.name}" không đúng định dạng ảnh (chỉ hỗ trợ JPG, PNG, WebP, GIF).`;
  }
  if (!Number.isFinite(file.size) || file.size <= 0) {
    return `Tệp "${file.name}" rỗng hoặc không đọc được.`;
  }
  if (file.size > MAX_IMAGE_FILE_SIZE_BYTES) {
    return `Ảnh "${file.name}" vượt quá giới hạn 5 MB.`;
  }
  return null;
}

export async function uploadMenuImageToCloudinary(
  file: File,
  options: { signal?: AbortSignal; config?: CloudinaryConfig } = {},
): Promise<CloudinaryUploadResult> {
  const config = options.config ?? getCloudinaryConfig();
  if (!isCloudinaryConfigured(config)) {
    throw new CloudinaryUploadError(
      "Chưa cấu hình Cloudinary (VITE_CLOUDINARY_CLOUD_NAME / VITE_CLOUDINARY_UPLOAD_PRESET).",
    );
  }

  const fileError = validateImageFile(file);
  if (fileError) {
    throw new CloudinaryUploadError(fileError);
  }

  const endpoint = `https://api.cloudinary.com/v1_1/${encodeURIComponent(config.cloudName)}/image/upload`;
  const formData = new FormData();
  formData.append("file", file);
  formData.append("upload_preset", config.uploadPreset);

  const signal = options.signal
    ? AbortSignal.any([options.signal, AbortSignal.timeout(30_000)])
    : AbortSignal.timeout(30_000);

  let response: Response;
  try {
    response = await fetch(endpoint, {
      method: "POST",
      body: formData,
      signal,
    });
  } catch (err) {
    if (err instanceof DOMException && err.name === "AbortError") {
      throw err;
    }
    throw new CloudinaryUploadError("Không thể kết nối Cloudinary. Vui lòng thử lại.");
  }

  let parsed: Record<string, unknown> | null = null;
  try {
    parsed = (await response.json()) as Record<string, unknown>;
  } catch {
    parsed = null;
  }

  if (!response.ok) {
    const cloudError = parsed?.error as { message?: unknown } | undefined;
    const detail = typeof cloudError?.message === "string" && cloudError.message
      ? cloudError.message
      : "Tải ảnh lên Cloudinary thất bại.";
    throw new CloudinaryUploadError(detail, response.status);
  }

  const secureUrl = typeof parsed?.secure_url === "string" ? parsed.secure_url.trim() : "";
  if (!secureUrl.startsWith("https://")) {
    throw new CloudinaryUploadError("Cloudinary không trả về đường dẫn ảnh HTTPS hợp lệ.");
  }

  return {
    secureUrl,
    publicId: typeof parsed?.public_id === "string" ? parsed.public_id : "",
    width: typeof parsed?.width === "number" ? parsed.width : undefined,
    height: typeof parsed?.height === "number" ? parsed.height : undefined,
    bytes: typeof parsed?.bytes === "number" ? parsed.bytes : undefined,
  };
}

/**
 * Deferred upload coordinator (SRP/DIP):
 * 1. Runs `saveDish()` first so backend validation (duplicate name, price, category) succeeds before touching Cloudinary.
 * 2. Only AFTER `saveDish()` succeeds, uploads `pendingFiles` to Cloudinary and persists the returned HTTPS URLs.
 */
export async function saveDishThenUploadImages<T extends { _id: string; name?: string }>(params: {
  existingUrls: readonly string[];
  pendingFiles: readonly File[];
  saveDish: () => Promise<T>;
  attachImages: (dishId: string, finalUrls: string[]) => Promise<unknown>;
  uploadFile?: (file: File) => Promise<CloudinaryUploadResult>;
}): Promise<{ dish: T; uploadedCount: number; uploadError?: string }> {
  const dish = await params.saveDish();
  if (params.pendingFiles.length === 0) {
    return { dish, uploadedCount: 0 };
  }

  const uploader = params.uploadFile ?? ((file: File) => uploadMenuImageToCloudinary(file));
  const uploadedUrls: string[] = [];
  try {
    for (const file of params.pendingFiles) {
      const uploaded = await uploader(file);
      if (!uploadedUrls.includes(uploaded.secureUrl)) {
        uploadedUrls.push(uploaded.secureUrl);
      }
    }
    const merged = [...params.existingUrls];
    for (const url of uploadedUrls) {
      if (!merged.includes(url)) {
        merged.push(url);
      }
    }
    await params.attachImages(dish._id, merged);
    return { dish, uploadedCount: uploadedUrls.length };
  } catch (err) {
    const detail = err instanceof Error ? err.message : "Tải ảnh lên Cloudinary thất bại.";
    return { dish, uploadedCount: uploadedUrls.length, uploadError: detail };
  }
}
