// Tieng chuong cua admin-fe (BR4-26, BR6-3): don moi, mon nau xong, khach goi, bep nhan mon.
// Trinh duyet chan am thanh truoc lan bam dau tien, nen unlockSound mo khoa o lan bam dau.

// Dung chung 1 AudioContext: trinh duyet chi cho phat sau lan bam dau tien vao trang.
let sound: AudioContext | null = null;
// Lay bo phat am thanh dung chung (tao lan dau)
const soundContext = () => (sound ??= new AudioContext());

/** Mo khoa am thanh o lan bam / go phim dau tien de chuong ve sau kem duoc (BR6-3). Tra ve ham go bo. */
export function unlockSound() {
  // Lan bam dau tien: mo khoa am thanh cho chuong
  const unlock = () => {
    try { void soundContext().resume(); } catch { /* trinh duyet khong ho tro Web Audio */ }
  };
  window.addEventListener("pointerdown", unlock, { once: true });
  window.addEventListener("keydown", unlock, { once: true });
  return () => {
    window.removeEventListener("pointerdown", unlock);
    window.removeEventListener("keydown", unlock);
  };
}

/** Chuong bao ngan bang Web Audio (khong can file am thanh). */
export function playBell() {
  try {
    const audio = soundContext();
    if (audio.state === "suspended") void audio.resume();
    [0, 0.18].forEach((delay) => {
      const tone = audio.createOscillator();
      const volume = audio.createGain();
      tone.frequency.value = 880;
      volume.gain.setValueAtTime(0.25, audio.currentTime + delay);
      volume.gain.exponentialRampToValueAtTime(0.001, audio.currentTime + delay + 0.15);
      tone.connect(volume).connect(audio.destination);
      tone.start(audio.currentTime + delay);
      tone.stop(audio.currentTime + delay + 0.16);
    });
  } catch {
    // Trinh duyet chan am thanh khi chua tuong tac voi trang: bo qua.
  }
}
