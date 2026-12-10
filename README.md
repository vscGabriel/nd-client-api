# nd-client-api

Serviço reativo de cadastro de clientes do ecossistema Raízes do Nordeste. É a fonte de verdade para o vínculo do pedido com o consumidor.

## Contrato

| Método | Rota | Finalidade |
|---|---|---|
| POST | `/v1/customers` | cria cliente com CPF único |
| GET | `/v1/customers/{clientCode}` | consulta somente cliente ativo |
| GET | `/v1/customers` | lista clientes ativos |
| PUT | `/v1/customers/{clientCode}` | altera nome e celular |
| DELETE | `/v1/customers/{clientCode}` | inativação lógica |

`client_code` é a chave primária UUID e `document_number` é único. A tabela `customer` registra `created_user`, `created_date`, `last_updated_user`, `last_updated_date` e `active`.

O `nd-order-api` consulta `GET /v1/customers/{clientCode}` antes de aceitar um pedido novo; cliente inexistente ou inativo resulta em `422`.

## Verificação

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
C:\Users\gvscc\apache-maven-3.9.16\bin\mvn.cmd test
```

O teste é integração: sobe PostgreSQL por Testcontainers, valida JSON com RestAssured/AssertJ e consulta a persistência após escrita.
