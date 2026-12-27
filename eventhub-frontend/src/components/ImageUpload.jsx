import { useRef, useState } from 'react';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import { imageSrc } from '../utils/image';

const MAX_BYTES = 5 * 1024 * 1024;

export default function ImageUpload({ value, onChange, label = 'Cover picture' }) {
  const inputRef = useRef(null);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');

  const handleFile = async (e) => {
    const file = e.target.files?.[0];
    e.target.value = ''; // lets the same file be chosen again
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please choose an image file (JPG, PNG, WebP or GIF).');
      return;
    }
    if (file.size > MAX_BYTES) {
      setError('The picture must be 5 MB or smaller.');
      return;
    }
    setError('');
    setUploading(true);
    try {
      const body = new FormData();
      body.append('file', file);
      const { data } = await api.post('/api/organizer/uploads', body);
      onChange(data.url);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="field">
      <label htmlFor="image-upload">{label}</label>
      {value && <img className="upload-preview" src={imageSrc(value)} alt="Selected" />}
      <div className="upload-actions">
        <input id="image-upload" ref={inputRef} type="file" hidden onChange={handleFile}
               accept="image/jpeg,image/png,image/webp,image/gif" />
        <button type="button" className="btn btn-outline btn-small" disabled={uploading}
                onClick={() => inputRef.current?.click()}>
          {uploading ? 'Uploading...' : value ? 'Change picture' : 'Choose picture'}
        </button>
        {value && !uploading && (
          <button type="button" className="link-danger" onClick={() => onChange('')}>Remove</button>
        )}
      </div>
      {error && <div className="inline-error" role="alert">{error}</div>}
      <span className="hint">JPG, PNG, WebP or GIF, up to 5 MB.</span>
    </div>
  );
}