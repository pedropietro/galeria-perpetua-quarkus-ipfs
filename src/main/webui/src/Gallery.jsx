import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  catalogFile,
  fetchMedia,
  fetchNode,
  formatBytes,
  groupCid,
  previewFile,
  thumbnailUrl,
} from './api.js'

export function Gallery() {
  const navigate = useNavigate()
  const [node, setNode] = useState(null)
  const [items, setItems] = useState([])
  const [loadError, setLoadError] = useState('')
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null)
  const [busy, setBusy] = useState('')
  const [notice, setNotice] = useState('')
  const [dragging, setDragging] = useState(false)

  useEffect(() => {
    let alive = true
    fetchNode()
      .then((value) => alive && setNode(value))
      .catch(() => {})
    fetchMedia()
      .then((value) => alive && setItems(value))
      .catch((error) => alive && setLoadError(error.message))
    return () => {
      alive = false
    }
  }, [])

  async function inspect(next) {
    setFile(next)
    setPreview(null)
    setNotice('')
    if (!next) return
    setBusy('Calculando o CID…')
    try {
      setPreview(await previewFile(next))
    } catch (error) {
      setNotice(error.message)
    } finally {
      setBusy('')
    }
  }

  async function catalog() {
    if (!file) return
    setBusy('Gravando a ficha, o S3 e o pin…')
    setNotice('')
    try {
      const result = await catalogFile(file, file.name)
      setNotice(result.message)
      navigate(`/ficha/${result.item.cid}`)
    } catch (error) {
      setNotice(error.message)
      setBusy('')
    }
  }

  return (
    <>
      <header className="mast">
        <div>
          <h1>Acervo CID</h1>
          <p className="lede">
            Os mesmos bytes produzem o mesmo CID. A ficha, a cópia no S3 e o pin do Kubo só apontam para essa identidade.
          </p>
        </div>
        {node && (
          <p className="peer">
            Peer persistente
            <span>{node.peerId}</span>
          </p>
        )}
      </header>

      <section className="ingest" aria-labelledby="ingest-title">
        <h2 id="ingest-title">Identificar bytes</h2>
        <label
          className={dragging ? 'drop drag' : 'drop'}
          onDragOver={(event) => {
            event.preventDefault()
            setDragging(true)
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(event) => {
            event.preventDefault()
            setDragging(false)
            const next = event.dataTransfer.files?.[0]
            if (next) inspect(next)
          }}
        >
          <input
            type="file"
            onChange={(event) => inspect(event.target.files?.[0] || null)}
          />
          <span>{file ? file.name : 'Solte um arquivo aqui ou escolha do disco.'}</span>
          <small>Calcular o CID já importa os blocos no nó local. Catalogar grava o resto.</small>
        </label>

        {busy && <p className="status">{busy}</p>}
        {notice && <p className="status warn">{notice}</p>}

        {preview && (
          <div className="cid-reveal" key={preview.cid}>
            <p className="cid-lead">
              {preview.alreadyInAcervo
                ? 'Estes bytes já têm ficha. O CID é o mesmo.'
                : 'Estes bytes produzem este CID, e vão produzir de novo.'}
            </p>
            <p className="cid">{groupCid(preview.cid)}</p>
            <dl className="facts compact">
              <div>
                <dt>Codec</dt>
                <dd>{preview.codec}</dd>
              </div>
              <div>
                <dt>Versão</dt>
                <dd>CIDv{preview.version}</dd>
              </div>
              <div>
                <dt>Multihash</dt>
                <dd>
                  {preview.multihashName} · {preview.digestBytes} bytes
                </dd>
              </div>
              <div>
                <dt>Tamanho</dt>
                <dd>{formatBytes(preview.sizeBytes)}</dd>
              </div>
            </dl>
            <div className="actions">
              <button type="button" onClick={catalog} disabled={Boolean(busy)}>
                {preview.alreadyInAcervo ? 'Confirmar o mesmo CID' : 'Catalogar'}
              </button>
              {preview.alreadyInAcervo && (
                <Link to={`/ficha/${preview.cid}`}>Abrir a ficha de {preview.existingName}</Link>
              )}
            </div>
          </div>
        )}
      </section>

      <section className="wall-wrap" aria-labelledby="wall-title">
        <h2 id="wall-title">Fichas</h2>
        {loadError && <p className="status warn">{loadError}</p>}
        {!loadError && items.length === 0 && (
          <p className="empty">O acervo ainda não tem fichas. O primeiro arquivo define o primeiro CID.</p>
        )}
        <div className="wall">
          {items.map((item) => (
            <Link key={item.cid} className="print" to={`/ficha/${item.cid}`}>
              <img src={thumbnailUrl(item.cid)} alt="" />
              <span className="print-name">{item.name}</span>
              <span className="print-cid">{groupCid(item.cid).split(' ').slice(0, 3).join(' ')}…</span>
              <span className={`stamp ${item.pinStatus === 'PINNED' ? 'ok' : 'bad'}`}>
                {item.pinStatus === 'PINNED' ? (item.cidMatchesKubo ? 'pinado' : 'outro cid') : 'sem pin'}
              </span>
            </Link>
          ))}
        </div>
      </section>
    </>
  )
}
