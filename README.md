# Acervo CID

Galeria de mídia imutável. O arquivo não tem outro nome: o CID IPFS calculado pelo nó embutido é a identidade. Os mesmos bytes produzem sempre o mesmo CID. A ficha no H2, o original e a miniatura no S3 e o pin no Kubo são índices dessa identidade, não um substituto dela.

Amostra da extensão [quarkus-ipfs](https://github.com/pedropietro/quarkus-ipfs) `0.11.0`.

[Português](#português) · [English](#english)

## Português

### O que a aplicação faz

Você solta um arquivo. A aplicação importa os bytes no nó Nabu embutido (`DagService.addFile`) e mostra o CID **antes** de catalogar. Se catalogar, grava:

- a ficha (nome, CID, chaves, tipo, tamanho, SHA-256, estado do pin) no H2;
- o original e uma miniatura JPEG no bucket S3 `acervo`;
- uma cópia pinada no Kubo, porque o nó embutido não oferece pin.

Soltar o mesmo arquivo de novo devolve o mesmo CID e aponta a ficha existente. Mudar um byte muda o CID. O nome do arquivo não entra no cálculo.

### O que a interface mostra

1. Solte um arquivo. O CID aparece **antes** de catalogar.
2. Solte o mesmo arquivo de novo. O CID não muda, e a ficha existente é apontada.
3. Mude um byte e o CID muda.
4. Abra a ficha: versão, codec, multihash, chaves S3, estado do pin e o CID que o Kubo devolveu.
5. **Verificar agora** relê o S3, recalcula o CID, confere o bloco local e compara `DagService.writeFile` com `DagService.getFile`.

Arquivos de até 256 KiB saem como CID **raw**, e o Kubo 0.43.1 devolve o mesmo CID. Acima disso o codec vira `dag-pb` e o CID do Kubo deixa de coincidir. `DagService.addFile` recebe o nome, mas o CID é só dos bytes.

### Arquitetura

```mermaid
flowchart LR
  browser["Navegador"] --> quinoa["Quarkus + Quinoa<br/>React em /"]
  quinoa --> api["REST /api"]
  api --> dag["DagService e BlockService<br/>nó Nabu embutido"]
  api --> s3["S3Client path-style"]
  api --> kuboClient["KuboClient.addFile pin=true"]
  api --> h2["H2 + Panache"]
  dag --> blocks["blockstore FILE<br/>volume /data/ipfs"]
  s3 --> floci["Floci 2.5.0 :4566<br/>bucket acervo"]
  kuboClient --> kubo["Kubo v0.43.1<br/>API :5001, gateway :8081"]
  h2 --> file["arquivo H2<br/>volume /data/h2"]
```

O pin é o `KuboClient.addFile(input, true)` contra o Kubo do Compose. O blockstore é `FILE` (fixo em build time) e a chave `quarkus.ipfs.identity-private-key` mantém o mesmo peer entre reinícios. Essa chave, no `application.properties`, é de demonstração: quem tem a chave é este peer.

| Dado | Onde |
| --- | --- |
| Blocos do CID | `var/ipfs` ou `/data/ipfs` |
| Original e miniatura | `s3://acervo/originals/{cid}` e `s3://acervo/thumbs/{cid}.jpg` |
| Nome, CID, chaves, tipo, tamanho, SHA-256, pin, data | tabela `media_item` |

### Versões

| Peça | Versão |
| --- | --- |
| Java | 21 |
| Quarkus BOM | 4.0.1 |
| quarkus-ipfs | 0.11.0 |
| quarkus-quinoa | 4.0.1 |
| quarkus-amazon-s3 | 4.0.0 |
| Hibernate ORM (via BOM) | 8.0.0.CR2 |
| H2 | 2.5.252 |
| Floci | `floci/floci:2.5.0` |
| Kubo | `ipfs/kubo:v0.43.1` |
| UI | Vite 7, React 19 |

O Quarkus 4 trocou `quarkus.hibernate-orm.database.generation` por `quarkus.hibernate-orm.schema-management.strategy`. O Quarkus 4 recusa o Maven 3.8. Use o wrapper (`./mvnw`) ou o Maven 3.9 ou mais novo.

### Teste local

Há três caminhos. O primeiro não precisa de Docker. Os outros dois sobem a interface.

#### 1. Testes automatizados, sem Docker

Pré-requisitos: JDK 21 e o Maven Wrapper deste repositório (ou Maven 3.9+).

```sh
./mvnw test
```

`CidDeterminismTest` confere o CID estável: os mesmos bytes, outro nome, um byte alterado, `getFile`, `writeFile`, `BlockService.has` e `BlockService.get`. `UploadFlowTest` cobre o fluxo de upload: pré-visualização do CID, deduplicação, miniatura JPEG, leitura pelo armazenamento de teste e pela rota IPFS, e o relatório de integridade. O perfil `test` desliga o Quinoa, o Dev Service de S3 e a checagem de saúde do Kubo, e usa H2 em memória.

#### 2. Stack completo com Docker Compose

Pré-requisitos: Docker Compose v2 e as portas 8080, 8081, 4566 e 5001 livres.

```sh
docker compose up --build
```

O que sobe:

| Serviço | Porta no host | Função |
| --- | --- | --- |
| `app` | 8080 | Quarkus, API e interface |
| `kubo` | 5001 e 8081 | API do Kubo e gateway |
| `floci` | 4566 | S3 compatível, path-style |

O Floci cria o bucket `acervo` num hook em `/etc/floci/init/ready.d`. A imagem 2.5.0 não traz AWS CLI; o script fala HTTP cru, que este Floci aceita sem assinatura. O app só sobe depois do Floci e do Kubo saudáveis. Volumes: `acervo-data` (H2 + blocos), `floci-data`, `kubo-data`.

Abra [http://127.0.0.1:8080](http://127.0.0.1:8080). Gateway do Kubo: [http://127.0.0.1:8081](http://127.0.0.1:8081). Saúde da aplicação: [http://127.0.0.1:8080/q/health/ready](http://127.0.0.1:8080/q/health/ready).

Na interface:

1. Arraste um arquivo pequeno (texto ou imagem, até 16 MiB).
2. Espere o CID calculado, ainda sem ficha.
3. Catalogue. A ficha abre com as chaves S3 e o estado do pin.
4. Solte o mesmo arquivo outra vez. O CID não muda e a resposta marca duplicata.
5. Altere um byte e repita. O CID muda.
6. Na ficha, use **Verificar agora**. O relatório deve dizer que o arquivo continua íntegro.

Um ciclo pela API, com o stack no ar:

```sh
./scripts/roundtrip.sh
```

O script cria um texto, faz `POST /api/media`, lê a ficha, o conteúdo, a rota IPFS e a miniatura, confere `intact: true`, baixa original e miniatura direto do Floci e, se houver CID do Kubo, consulta `pin/ls`. A última linha é `roundtrip ok`.

#### 3. Modo de desenvolvimento

Pré-requisitos: JDK 21, Maven 3.9+ (ou `./mvnw`) e Node.js 22 no `PATH`. O Quinoa sobe o Vite da UI.

```sh
./mvnw quarkus:dev
```

Sem Compose, o Dev Service de S3 sobe um Floci para o perfil `dev`. O pin fica `FAILED` até existir um Kubo em `http://127.0.0.1:5001`. A ficha, o CID e o S3 funcionam mesmo assim. A UI fica em [http://127.0.0.1:8080](http://127.0.0.1:8080). O Vite do Quinoa escuta em 5174 e o Quarkus faz o proxy.

Para usar o Floci e o Kubo do Compose, sem construir a imagem do app:

```sh
docker compose up floci kubo
QUARKUS_S3_ENDPOINT_OVERRIDE=http://127.0.0.1:4566 ./mvnw quarkus:dev
```

O `endpoint-override` desliga o Dev Service. Sem ele, os dois Floci disputam a porta 4566.

### Fluxo de uma catalogação

1. `POST /api/media/preview` importa os bytes com `DagService.addFile` e devolve o CID. Isso já grava blocos no nó local.
2. `POST /api/media` importa de novo (o CID tem de bater), grava original e miniatura no S3, pede `KuboClient.addFile(pin=true)`, confirma com `pin/ls` e insere a linha no H2.
3. Se o CID já tem ficha, a resposta é 200 com `duplicate: true`. O nome antigo permanece.
4. `GET /api/media/{cid}/content` lê o original no S3. `GET /api/media/{cid}/ipfs` lê os mesmos bytes pelo nó embutido.
5. `POST /api/media/{cid}/verify` relê tudo e diz se continua íntegro.
6. `POST /api/media/{cid}/pin` repete o pin.

Limite desta amostra: 16 MiB por arquivo. `GET /api/node` devolve o peer, o caminho do blockstore, a URL do Kubo e o bucket.

### Observação sobre o quarkus-ipfs 0.11.0

Medido contra Kubo v0.43.1:

- Até 256 KiB o CID do `DagService` e o do `KuboClient.addFile(..., true)` são o mesmo CID raw, e `pin/ls` lista esse CID.
- 300 KiB já diverge. Os dois CIDs são `dag-pb` e o Kubo chega a pinar, mas não é o CID da ficha. O `add` do cliente pede só `cid-version=1`; não há parâmetro para folhas cruas nem para o teto de 174 links que o `DagService` usa. A amostra guarda os dois CIDs e não chama isso de falha de integridade.

`DagService.addFile(String name, InputStream)` não usa `name` no CID. Dois nomes com os mesmos bytes são o mesmo arquivo.

Juntar `future.join()` de `DagService` ou `BlockService` dentro de um `@Transactional` do Narayana coloca o worker do `ManagedExecutor` na mesma transação. O commit pode falhar com “multiple threads active” / “Enlisted connection used without active transaction”. O serviço desta amostra faz o IPFS fora da transação e abre uma transação curta só para o H2.

## English

Acervo CID is a small immutable media gallery. The IPFS CID from the embedded Nabu node is the file's identity: the same bytes always yield the same CID. The H2 row, the original and the JPEG thumbnail in S3, and the Kubo pin are indexes of that identity. They do not replace it.

This repository is a sample of the [quarkus-ipfs](https://github.com/pedropietro/quarkus-ipfs) extension, version `0.11.0`.

### What the application does

Drop a file. The application imports the bytes into the embedded Nabu node (`DagService.addFile`) and shows the CID **before** it catalogs anything. Cataloging then stores:

- the record (name, CID, object keys, media type, size, SHA-256, pin state) in H2;
- the original and a JPEG thumbnail in the S3 bucket `acervo`;
- a pinned copy in Kubo, because the embedded node cannot pin.

Dropping the same file again returns the same CID and points at the existing record. Changing one byte changes the CID. The file name is not part of the hash.

### What the interface shows

1. Drop a file. The CID appears **before** cataloging.
2. Drop the same file again. The CID does not change, and the existing record is selected.
3. Change one byte and the CID changes.
4. Open the record: version, codec, multihash, S3 keys, pin state, and the CID Kubo returned.
5. **Verificar agora** rereads S3, recomputes the CID, checks the local block, and compares `DagService.writeFile` with `DagService.getFile`. The button label is Portuguese.

Files up to 256 KiB are stored as a **raw** CID, and Kubo 0.43.1 returns that same CID. Above that size the codec becomes `dag-pb` and Kubo's CID no longer matches. `DagService.addFile` receives the name, but the CID is computed from the bytes alone.

### Architecture

```mermaid
flowchart LR
  browser["Browser"] --> quinoa["Quarkus + Quinoa<br/>React at /"]
  quinoa --> api["REST /api"]
  api --> dag["DagService and BlockService<br/>embedded Nabu node"]
  api --> s3["path-style S3Client"]
  api --> kuboClient["KuboClient.addFile pin=true"]
  api --> h2["H2 + Panache"]
  dag --> blocks["FILE blockstore<br/>volume /data/ipfs"]
  s3 --> floci["Floci 2.5.0 :4566<br/>bucket acervo"]
  kuboClient --> kubo["Kubo v0.43.1<br/>API :5001, gateway :8081"]
  h2 --> file["H2 file<br/>volume /data/h2"]
```

Pinning is `KuboClient.addFile(input, true)` against the Kubo service from Compose. The blockstore is `FILE` (fixed at build time). `quarkus.ipfs.identity-private-key` keeps the same peer across restarts. The key in `application.properties` is a demo key: anyone who has it is this peer.

| Data | Where |
| --- | --- |
| CID blocks | `var/ipfs` or `/data/ipfs` |
| Original and thumbnail | `s3://acervo/originals/{cid}` and `s3://acervo/thumbs/{cid}.jpg` |
| Name, CID, keys, type, size, SHA-256, pin, date | `media_item` table |

### Versions

| Piece | Version |
| --- | --- |
| Java | 21 |
| Quarkus BOM | 4.0.1 |
| quarkus-ipfs | 0.11.0 |
| quarkus-quinoa | 4.0.1 |
| quarkus-amazon-s3 | 4.0.0 |
| Hibernate ORM (via the BOM) | 8.0.0.CR2 |
| H2 | 2.5.252 |
| Floci | `floci/floci:2.5.0` |
| Kubo | `ipfs/kubo:v0.43.1` |
| UI | Vite 7, React 19 |

Quarkus 4 replaced `quarkus.hibernate-orm.database.generation` with `quarkus.hibernate-orm.schema-management.strategy`. Quarkus 4 refuses Maven 3.8. Use the wrapper (`./mvnw`) or Maven 3.9 or newer.

### Local testing

There are three paths. The first does not need Docker. The other two start the interface.

#### 1. Automated tests, no Docker

Requirements: JDK 21 and this repository's Maven Wrapper (or Maven 3.9+).

```sh
./mvnw test
```

`CidDeterminismTest` checks a stable CID: the same bytes, a different name, one changed byte, `getFile`, `writeFile`, `BlockService.has`, and `BlockService.get`. `UploadFlowTest` covers the upload flow: CID preview, deduplication, the JPEG thumbnail, reading through the test store and the IPFS route, and the integrity report. The `test` profile turns off Quinoa, the S3 Dev Service, and the Kubo health check, and uses an in-memory H2 database.

#### 2. Full stack with Docker Compose

Requirements: Docker Compose v2, with ports 8080, 8081, 4566, and 5001 free.

```sh
docker compose up --build
```

What starts:

| Service | Host port | Role |
| --- | --- | --- |
| `app` | 8080 | Quarkus, the API, and the UI |
| `kubo` | 5001 and 8081 | Kubo API and gateway |
| `floci` | 4566 | Path-style S3-compatible store |

Floci creates the `acervo` bucket from a hook in `/etc/floci/init/ready.d`. Image 2.5.0 does not ship the AWS CLI; the script speaks raw HTTP, which this Floci accepts without a signature. The app starts only after Floci and Kubo are healthy. Volumes: `acervo-data` (H2 and blocks), `floci-data`, `kubo-data`.

Open [http://127.0.0.1:8080](http://127.0.0.1:8080). Kubo gateway: [http://127.0.0.1:8081](http://127.0.0.1:8081). Application readiness: [http://127.0.0.1:8080/q/health/ready](http://127.0.0.1:8080/q/health/ready).

In the UI:

1. Drop a small file (text or an image, up to 16 MiB).
2. Wait for the computed CID. There is no record yet.
3. Catalog it. The record opens with the S3 keys and the pin state.
4. Drop the same file again. The CID stays the same and the response marks a duplicate.
5. Change one byte and repeat. The CID changes.
6. On the record, use **Verificar agora**. The report should say the file is still intact.

One API cycle, with the stack running:

```sh
./scripts/roundtrip.sh
```

The script writes a text file, `POST`s it to `/api/media`, reads the record, the content, the IPFS route, and the thumbnail, checks `intact: true`, downloads the original and the thumbnail straight from Floci, and, when Kubo returned a CID, queries `pin/ls`. The last line is `roundtrip ok`.

#### 3. Development mode

Requirements: JDK 21, Maven 3.9+ (or `./mvnw`), and Node.js 22 on `PATH`. Quinoa starts the UI's Vite server.

```sh
./mvnw quarkus:dev
```

Without Compose, the S3 Dev Service starts a Floci container for the `dev` profile. The pin stays `FAILED` until a Kubo node is listening at `http://127.0.0.1:5001`. The record, the CID, and S3 still work. The UI is at [http://127.0.0.1:8080](http://127.0.0.1:8080). Quinoa's Vite listens on 5174 and Quarkus proxies it.

To use Compose's Floci and Kubo without building the app image:

```sh
docker compose up floci kubo
QUARKUS_S3_ENDPOINT_OVERRIDE=http://127.0.0.1:4566 ./mvnw quarkus:dev
```

`endpoint-override` turns the Dev Service off. Without it, the two Floci containers both try to bind port 4566.

### One cataloging flow

1. `POST /api/media/preview` imports the bytes with `DagService.addFile` and returns the CID. This already writes blocks on the local node.
2. `POST /api/media` imports again (the CID must match), stores the original and the thumbnail in S3, calls `KuboClient.addFile(pin=true)`, confirms with `pin/ls`, and inserts the H2 row.
3. If that CID already has a record, the response is 200 with `duplicate: true`. The previous name is kept.
4. `GET /api/media/{cid}/content` reads the original from S3. `GET /api/media/{cid}/ipfs` reads the same bytes from the embedded node.
5. `POST /api/media/{cid}/verify` rereads everything and reports whether it is still intact.
6. `POST /api/media/{cid}/pin` retries the pin.

This sample accepts at most 16 MiB per file. `GET /api/node` returns the peer, the blockstore path, the Kubo URL, and the bucket.

### Note on quarkus-ipfs 0.11.0

Measured against Kubo v0.43.1:

- Up to 256 KiB, the `DagService` CID and the `KuboClient.addFile(..., true)` CID are the same raw CID, and `pin/ls` lists that CID.
- At 300 KiB they already diverge. Both CIDs are `dag-pb` and Kubo does pin a CID, but it is not the record's CID. The client's `add` asks only for `cid-version=1`. There is no parameter for raw leaves or for the 174-link cap that `DagService` uses. The sample stores both CIDs and does not treat the difference as an integrity failure.

`DagService.addFile(String name, InputStream)` does not use `name` in the CID. Two names with the same bytes are the same file.

Joining a `DagService` or `BlockService` future inside a Narayana `@Transactional` method puts the `ManagedExecutor` worker on the same transaction. Commit can fail with “multiple threads active” / “Enlisted connection used without active transaction”. This sample does the IPFS work outside the transaction and opens a short transaction only for H2.
