# Acervo CID

Galeria de mídia imutável. O arquivo não tem outro nome: o CID IPFS calculado pelo nó embutido é a identidade. Os mesmos bytes produzem sempre o mesmo CID. A ficha no H2, o original e a miniatura no S3 e o pin no Kubo são índices dessa identidade, não um substituto dela.

Amostra da extensão [quarkus-ipfs](https://github.com/pedropietro/quarkus-ipfs) `0.11.0`.

[English](#english)

## O que a interface mostra

1. Solte um arquivo. O CID aparece **antes** de catalogar.
2. Solte o mesmo arquivo de novo. O CID não muda, e a ficha existente é apontada.
3. Mude um byte e o CID muda.
4. Abra a ficha: versão, codec, multihash, chaves S3, estado do pin e o CID que o Kubo devolveu.
5. **Verificar agora** relê o S3, recalcula o CID, confere o bloco local e compara `DagService.writeFile` com `DagService.getFile`.

Arquivos de até 256 KiB saem como CID **raw**, e o Kubo 0.43.1 devolve o mesmo CID. Acima disso o codec vira `dag-pb` e o CID do Kubo deixa de coincidir. O nome do arquivo não entra no cálculo: `DagService.addFile` recebe o nome, mas o CID é só dos bytes.

## Arquitetura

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

O nó Nabu não oferece pin. O pin é o `KuboClient.addFile(input, true)` contra o Kubo do Compose. O blockstore é `FILE` (fixo em build time) e a chave `quarkus.ipfs.identity-private-key` mantém o mesmo peer entre reinícios.

| Dado | Onde |
| --- | --- |
| Blocos do CID | `var/ipfs` ou `/data/ipfs` |
| Original e miniatura | `s3://acervo/originals/{cid}` e `s3://acervo/thumbs/{cid}.jpg` |
| Nome, CID, chaves, tipo, tamanho, SHA-256, pin, data | tabela `media_item` |

## Versões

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

O Quarkus 4 trocou `quarkus.hibernate-orm.database.generation` por `quarkus.hibernate-orm.schema-management.strategy`.

## Subir com Docker

Pré-requisitos: Docker Compose v2 e porta livre em 8080, 8081, 4566 e 5001.

```sh
docker compose up --build
```

O Floci cria o bucket `acervo` num hook em `/etc/floci/init/ready.d` (a imagem 2.5.0 não traz AWS CLI; o script fala HTTP cru, que este Floci aceita sem assinatura). O app só sobe depois do Floci e do Kubo saudáveis. Volumes: `acervo-data` (H2 + blocos), `floci-data`, `kubo-data`.

Abra [http://127.0.0.1:8080](http://127.0.0.1:8080). Gateway do Kubo: [http://127.0.0.1:8081](http://127.0.0.1:8081).

Um ciclo pela API, com o stack no ar:

```sh
./scripts/roundtrip.sh
```

## Modo dev

`./mvnw quarkus:dev` (Java 21, Maven 3.9 ou o wrapper, Node 22 no `PATH` para o Quinoa). O Quarkus 4 recusa o Maven 3.8.

Sem Compose, o Dev Service de S3 sobe um Floci para o perfil `dev`. O pin fica `FAILED` até existir um Kubo em `http://127.0.0.1:5001`. A ficha, o CID e o S3 funcionam mesmo assim. UI em [http://127.0.0.1:8080](http://127.0.0.1:8080); o Vite do Quinoa escuta em 5174 e o Quarkus faz o proxy.

Com o Floci e o Kubo do Compose, e sem o serviço `app`:

```sh
docker compose up floci kubo
QUARKUS_S3_ENDPOINT_OVERRIDE=http://127.0.0.1:4566 ./mvnw quarkus:dev
```

O `endpoint-override` desliga o Dev Service, senão os dois Floci disputam a 4566.

Testes, sem Docker:

```sh
./mvnw test
```

Eles cobrem o CID estável (mesmo bytes, outro nome, um byte alterado, `getFile`, `writeFile`, `BlockService.has`/`get`) e o fluxo de upload: deduplicação, miniatura JPEG, leitura pelo S3 de teste e pela rota IPFS, e o relatório de integridade.

## Fluxo de uma catalogação

1. `POST /api/media/preview` importa os bytes com `DagService.addFile` e devolve o CID. Isso já grava blocos no nó local.
2. `POST /api/media` importa de novo (o CID tem de bater), grava original e miniatura no S3, pede `KuboClient.addFile(pin=true)`, confirma com `pin/ls` e insere a linha no H2.
3. Se o CID já tem ficha, a resposta é 200 com `duplicate: true`. O nome antigo permanece.
4. `POST /api/media/{cid}/verify` relê tudo e diz se continua íntegro.
5. `POST /api/media/{cid}/pin` repete o pin.

Limite desta amostra: 16 MiB por arquivo.

## Observação sobre o quarkus-ipfs 0.11.0

Medido contra Kubo v0.43.1:

- Até 256 KiB o CID do `DagService` e o do `KuboClient.addFile(..., true)` são o mesmo CID raw, e `pin/ls` lista esse CID.
- 300 KiB já diverge. Os dois CIDs são `dag-pb` e o Kubo chega a pinar, mas não é o CID da ficha. O `add` do cliente pede só `cid-version=1`; não há parâmetro para folhas cruas nem para o teto de 174 links que o `DagService` usa. A amostra guarda os dois CIDs e não chama isso de falha de integridade.

`DagService.addFile(String name, InputStream)` não usa `name` no CID. Dois nomes com os mesmos bytes são o mesmo arquivo. É o que a galeria quer; o parâmetro hoje não tem efeito.

Juntar `future.join()` de `DagService` ou `BlockService` dentro de um `@Transactional` do Narayana coloca o worker do `ManagedExecutor` na mesma transação. O commit pode falhar com “multiple threads active” / “Enlisted connection used without active transaction”. O serviço desta amostra faz o IPFS fora da transação e abre uma transação curta só para o H2.

A chave de identidade no `application.properties` é de demonstração. Quem tem a chave é este peer.

## English

Acervo CID is a small immutable media gallery. The IPFS CID from the embedded Nabu node is the file's identity: the same bytes always yield the same CID. H2 stores the catalog row, Floci (S3, path-style) stores the original and a JPEG thumbnail, and Kubo pins a copy because the embedded node cannot pin.

```sh
docker compose up --build
./mvnw test
./mvnw quarkus:dev
```

Open http://127.0.0.1:8080. Drop a file, read the CID before saving, drop it again, then open the record and run the integrity check. See the sections above for ports, volumes, and the Kubo CID mismatch on single-block files.
