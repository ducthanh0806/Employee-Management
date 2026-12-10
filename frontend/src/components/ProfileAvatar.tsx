export interface AvatarPreset {
  id: string;
  label: string;
  background: string;
  color: string;
}

export const AVATAR_PRESETS: AvatarPreset[] = [
  {
    id: 'preset:blue',
    label: 'Xanh dương',
    background: 'linear-gradient(135deg, #3b82f6 0%, #1d4ed8 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:emerald',
    label: 'Xanh ngọc',
    background: 'linear-gradient(135deg, #10b981 0%, #047857 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:violet',
    label: 'Tím',
    background: 'linear-gradient(135deg, #8b5cf6 0%, #6d28d9 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:amber',
    label: 'Vàng cam',
    background: 'linear-gradient(135deg, #f59e0b 0%, #b45309 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:rose',
    label: 'Hồng đỏ',
    background: 'linear-gradient(135deg, #f43f5e 0%, #be123c 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:teal',
    label: 'Xanh lam',
    background: 'linear-gradient(135deg, #14b8a6 0%, #0f766e 100%)',
    color: '#ffffff',
  },
  {
    id: 'preset:slate',
    label: 'Xám đá',
    background: 'linear-gradient(135deg, #64748b 0%, #334155 100%)',
    color: '#ffffff',
  },
];

const ALLOWED_IMAGE_TYPES = new Set([
  'image/png',
  'image/jpeg',
  'image/webp',
  'image/gif',
]);
const MAX_RAW_FILE_BYTES = 5 * 1024 * 1024;
const MAX_DATA_URL_LENGTH = 350_000;

const DEFAULT_AVATAR_PRESET =
  AVATAR_PRESETS.find((p) => p.id === 'preset:slate') ??
  AVATAR_PRESETS[AVATAR_PRESETS.length - 1];

export async function resizeImageFileToDataUrl(file: File, maxSize = 256): Promise<string> {
  if (!ALLOWED_IMAGE_TYPES.has(file.type)) {
    throw new Error('Chỉ hỗ trợ ảnh định dạng PNG, JPEG, WEBP hoặc GIF.');
  }
  if (file.size > MAX_RAW_FILE_BYTES) {
    throw new Error('Kích thước ảnh gốc không được vượt quá 5MB.');
  }

  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const image = new Image();
      image.onload = () => resolve(image);
      image.onerror = () => reject(new Error('Không thể đọc tệp ảnh đã chọn.'));
      image.src = objectUrl;
    });

    const side = Math.min(img.width, img.height);
    const targetSize = Math.min(maxSize, Math.max(64, side));
    const sx = Math.max(0, Math.floor((img.width - side) / 2));
    const sy = Math.max(0, Math.floor((img.height - side) / 2));

    const canvas = document.createElement('canvas');
    canvas.width = targetSize;
    canvas.height = targetSize;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      throw new Error('Trình duyệt không hỗ trợ xử lý ảnh.');
    }
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, targetSize, targetSize);
    ctx.drawImage(img, sx, sy, side, side, 0, 0, targetSize, targetSize);

    for (const mime of ['image/jpeg', 'image/webp']) {
      for (const quality of [0.85, 0.72, 0.55]) {
        const dataUrl = canvas.toDataURL(mime, quality);
        if (dataUrl.startsWith(`data:${mime};base64,`) && dataUrl.length <= MAX_DATA_URL_LENGTH) {
          return dataUrl;
        }
      }
    }
    throw new Error('Ảnh sau khi nén vẫn vượt quá giới hạn dung lượng.');
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

interface ProfileAvatarProps {
  name: string;
  avatar?: string | null;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export function ProfileAvatar({
  name,
  avatar,
  size = 'md',
  className = '',
}: ProfileAvatarProps) {
  const safeName = name?.trim() || 'Nhân viên';
  const isImageDataUrl =
    typeof avatar === 'string' &&
    /^data:image\/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(avatar);

  if (isImageDataUrl) {
    return (
      <span
        className={`profile-avatar profile-avatar-${size} ${className}`.trim()}
        title={safeName}
      >
        <img className="profile-avatar-img" src={avatar} alt={safeName} />
      </span>
    );
  }

  const preset =
    AVATAR_PRESETS.find((p) => p.id === avatar) ?? DEFAULT_AVATAR_PRESET;

  return (
    <span
      className={`profile-avatar profile-avatar-${size} ${className}`.trim()}
      style={{ background: preset.background, color: preset.color }}
      title={safeName}
      aria-label={safeName}
    >
      <svg
        viewBox="0 0 24 24"
        fill="currentColor"
        className="profile-avatar-svg"
        aria-hidden="true"
      >
        <path d="M12 12a4.5 4.5 0 1 0-4.5-4.5A4.5 4.5 0 0 0 12 12Zm0 2c-4.42 0-8 2.24-8 5v1h16v-1c0-2.76-3.58-5-8-5Z" />
      </svg>
    </span>
  );
}
