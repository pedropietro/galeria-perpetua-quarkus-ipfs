import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  contentUrl,
  fetchItem,
  fetchNode,
  formatBytes,
  groupCid,
  ipfsUrl,
  previewFile,
  retryPin,
  thumbnailUrl,
  verifyItem,
} from './api.js'

export function Detail() {
  const { cid: rawCid } = useParams()
  const [item, setItem] = useState(null)
  const [node, setNode] = useState(null)
  const [error, setError] = useState('')
  const [report, setReport] = useState(null)
  const [busy, setBusy] = useState('')
  const [compare, setCompare] = useState(null)
  const [copied, setCopied] = useState(false)

  useEffect(() => {
    let alive = true
    setItem(null)
    setReport(null)
    setCompare(null)
    setError('')
    fetchItem(rawCid)
      .then((value) => alive && setItem(value))
      .catch((failure) => alive && setError(failure.message))
    fetchNode()
      .then((value) => alive && setNode(value))
      .catch(() => {})
    return () => {
      alive = false
    }
  }, [rawCid])

  async function verify() {
    setBusy('Relendo S3, blocos e UnixFS…')
    setReport(null)
    try {
      setReport(await verifyItem(item.cid))
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy('')
    }
  }

  async function pinAgain() {
    setBusy('Pedindo o pin ao Kubo…')
    try {
      setItem(await retryPin(item.cid))
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy('')
    }
  }

  async function compareFile(file) {
    if (!file) return
    setBusy('Calculando o CID deste arquivo…')
    setCompare(null)
    try {
      setCompare(await previewFile(file))
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy('')
    }
  }

  async function copyCid() {
    try {
      await navigator.clipboard.writeText(item.cid)
      setCopied(true)
    } catch {
      setCopied(false)
    }
  }

  if (error && !item) {
    return (
      <article className="detail">
        <Link className="back" to="/">
          Voltar ao acervo
        </Link>
        <p className="status warn">{error}</p>
      </article>
    )
  }

  if (!item) {
    return (
      <article className="detail">
        <p className="status">Abrindo a ficha…</p>
      </article>
    )
  }

  const image = item.contentType?.startsWith('image/') && !item.contentType.includes('svg')
  const gateway = node && item.kuboCid ? `${node.kuboGatewayUrl.replace(/\/$/, '')}/ipfs/${item.kuboCid}` : null
  const same = compare && compare.cid === item.cid

  return (
    <article className="detail">
      <Link className="back" to="/">
        Voltar ao acervo
      </Link>
      <div className="detail-grid">
        <figure className="plate">
          <img src={image ? contentUrl(item.cid) : thumbnailUrl(item.cid)} alt={item.name} />
        </figure>
        <div>
          <h1>{item.name}</h1>
          <p className="cid">{groupCid(item.cid)}</p>
          <div className="actions">
            <button type="button" onClick={copyCid}>
              {copied ? 'CID copiado' : 'Copiar CID'}
            </button>
            <a href={contentUrl(item.cid)}>Original no S3</a>
            <a href={ipfsUrl(item.cid)}>Bytes via IPFS</a>
          </div>
          <Seal item={item} />
        </div>
      </div>

      <section>
        <h2>O que este CID diz</h2>
        <p className="prose">
          {item.codec === 'raw'
            ? 'Cabe num bloco só. O CID aponta para os bytes crus, sem envelope UnixFS. Por isso o nome do arquivo não entra na conta.'
            : 'O arquivo passou de um bloco. O CID é a raiz UnixFS do DagService: folhas cruas de 256 KiB e no máximo 174 links por nó. O KuboClient pede o mesmo layout, então o CID do pin deve coincidir.'}
        </p>
        <dl className="facts">
          <div>
            <dt>Versão</dt>
            <dd>CIDv{item.cidVersion}</dd>
          </div>
          <div>
            <dt>Codec</dt>
            <dd>{item.codec}</dd>
          </div>
          <div>
            <dt>Multihash</dt>
            <dd>{item.multihashName}</dd>
          </div>
          <div>
            <dt>Dígito</dt>
            <dd className="break">{item.digestHex}</dd>
          </div>
          <div>
            <dt>Tamanho do dígito</dt>
            <dd>{item.digestBytes} bytes</dd>
          </div>
          <div>
            <dt>Tamanho do arquivo</dt>
            <dd>{formatBytes(item.sizeBytes)}</dd>
          </div>
          <div>
            <dt>Tipo</dt>
            <dd>{item.contentType}</dd>
          </div>
          <div>
            <dt>SHA-256 dos bytes</dt>
            <dd className="break">{item.sha256}</dd>
          </div>
          <div>
            <dt>Bloco local</dt>
            <dd>{item.blockPresent ? 'presente no blockstore' : 'ausente no blockstore'}</dd>
          </div>
          <div>
            <dt>Chave S3 do original</dt>
            <dd>{item.s3OriginalKey}</dd>
          </div>
          <div>
            <dt>Chave S3 da miniatura</dt>
            <dd>{item.s3ThumbKey}</dd>
          </div>
          <div>
            <dt>Catalogado</dt>
            <dd>{new Date(item.createdAt).toLocaleString('pt-BR')}</dd>
          </div>
        </dl>
      </section>

      <section>
        <h2>Pin no Kubo</h2>
        <p className="prose">{pinCopy(item)}</p>
        <dl className="facts">
          <div>
            <dt>Estado</dt>
            <dd>{item.pinStatus === 'PINNED' ? 'pinado' : 'não confirmado'}</dd>
          </div>
          <div>
            <dt>CID do Kubo</dt>
            <dd className="break">{item.kuboCid || '—'}</dd>
          </div>
          <div>
            <dt>Igual ao CID do acervo</dt>
            <dd>{item.cidMatchesKubo ? 'sim' : 'não'}</dd>
          </div>
          <div>
            <dt>Detalhe</dt>
            <dd>{item.pinDetail || '—'}</dd>
          </div>
        </dl>
        <div className="actions">
          <button type="button" onClick={pinAgain} disabled={Boolean(busy)}>
            Pedir o pin de novo
          </button>
          {gateway && (
            <a href={gateway} target="_blank" rel="noreferrer">
              Abrir o CID do Kubo no gateway
            </a>
          )}
        </div>
      </section>

      <section>
        <h2>Integridade</h2>
        <p className="prose">
          A verificação relê o original no S3, recalcula o CID com o DagService, confere o bloco com o BlockService e
          compara <span className="mono">writeFile</span> com <span className="mono">getFile</span>.
        </p>
        <button type="button" onClick={verify} disabled={Boolean(busy)}>
          Verificar agora
        </button>
        {busy && <p className="status">{busy}</p>}
        {report && <Report report={report} />}
      </section>

      <section>
        <h2>Os mesmos bytes?</h2>
        <label className="drop slim">
          <input type="file" onChange={(event) => compareFile(event.target.files?.[0] || null)} />
          <span>Solte outro arquivo para ver se o CID coincide com esta ficha.</span>
        </label>
        {compare && (
          <p className={same ? 'status ok' : 'status warn'}>
            {same
              ? 'Os bytes batem. O CID desta ficha apareceu de novo.'
              : `Estes bytes são outro CID: ${compare.cid}`}
          </p>
        )}
        {compare && !same && compare.alreadyInAcervo && (
          <Link to={`/ficha/${compare.cid}`}>Abrir a ficha desse outro CID</Link>
        )}
        {error && item && <p className="status warn">{error}</p>}
      </section>
    </article>
  )
}

function pinCopy(item) {
  if (item.pinStatus === 'PINNED' && item.cidMatchesKubo) {
    return 'O Kubo pinou o mesmo CID que o acervo usa como identidade.'
  }
  if (item.pinStatus === 'PINNED') {
    return 'O Kubo pinou uma cópia, mas o CID dele não é o desta ficha. O quarkus-ipfs 1.0.1 pede nos dois lados o mesmo UnixFS: folhas cruas, blocos de 256 KiB e no máximo 174 links. Essa diferença não é o comportamento esperado. A identidade da ficha continua sendo o CID do nó embutido. O pin/ls confirma o CID do Kubo.'
  }
  return 'O pin não foi confirmado. O nó embutido não guarda pin; sem o Kubo, a ficha existe e o bloco local também, mas nada impede uma coleta de lixo do lado do Kubo.'
}

function Seal({ item }) {
  const label = item.pinStatus === 'PINNED' ? (item.cidMatchesKubo ? 'pinado' : 'outro cid') : 'sem pin'
  const tone = item.pinStatus === 'PINNED' && item.cidMatchesKubo ? 'ok' : 'bad'
  return (
    <p className={`seal ${tone}`} aria-label={`Pin ${label}`}>
      {label}
    </p>
  )
}

function Report({ report }) {
  const rows = [
    ['Bloco presente', report.blockPresent],
    ['Bloco cru igual ao arquivo', report.rawBlockMatchesPayload],
    ['IPFS bate com o SHA-256 guardado', report.ipfsBytesMatchStoredHash],
    ['S3 bate com o SHA-256 guardado', report.s3BytesMatchStoredHash],
    ['CID recalculado é o mesmo', report.recomputedCidMatches],
  ]
  return (
    <div className="report">
      <p className={report.intact ? 'seal ok' : 'seal bad'}>{report.intact ? 'íntegro' : 'divergente'}</p>
      <ul>
        {rows.map(([label, ok]) => (
          <li key={label}>
            <span>{ok ? 'sim' : 'não'}</span>
            {label}
          </li>
        ))}
      </ul>
      <p className="mono break">CID recalculado {report.recomputedCid}</p>
    </div>
  )
}
