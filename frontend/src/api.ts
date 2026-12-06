export class ErroApi extends Error {
  constructor(public status: number, detalhe?:string) {
    super(detalhe ?? ({400:'Dados inválidos. Confira os campos.',401:'Sua sessão expirou. Entre novamente.',403:'Acesso não permitido ou proteção de sessão.',404:'Registro não encontrado.',409:'Conflito: registro duplicado, saldo insuficiente ou estado inválido.',429:'Muitas tentativas de acesso. Tente novamente mais tarde.',500:'O servidor encontrou um erro. Tente novamente.',502:'Não foi possível conectar ao servidor.',503:'Serviço temporariamente indisponível.',504:'O servidor demorou para responder.'} as Record<number,string>)[status] ?? 'Não foi possível concluir a solicitação.');
  }
}
async function resposta<T>(r: Response): Promise<T> {
  if (!r.ok) {
    let detalhe: string|undefined;
    if (r.status === 429) {
      const segundos = Number(r.headers.get('Retry-After'));
      if (Number.isSafeInteger(segundos) && segundos > 0) {
        detalhe = `Muitas tentativas de acesso. Tente novamente em ${segundos} ${segundos === 1 ? 'segundo' : 'segundos'}.`;
      }
    }
    if(r.status===409){
      const corpo=await r.json().catch(()=>null);
      if(corpo?.codigo==='CATEGORIA_VINCULADA'){
        detalhe='Esta categoria tem vínculos com produtos ou com o histórico do estoque. Você pode desativá-la pela opção Editar.';
      }
      if(corpo?.codigo==='SALDO_INSUFICIENTE' && Number.isSafeInteger(corpo.saldoDisponivel) && corpo.saldoDisponivel>=0){
        const saldo=corpo.saldoDisponivel;
        detalhe='Estoque insuficiente. Saldo disponível: '+saldo.toLocaleString('pt-BR')+(saldo===1?' unidade.':' unidades.');
      }
    }
    throw new ErroApi(r.status,detalhe);
  }
  if (r.status===204 || r.headers.get('content-length')==='0') return undefined as T;
  const texto=await r.text();
  return texto ? JSON.parse(texto) as T : undefined as T;
}
export async function api<T>(rota: string, metodo='GET', dados?: unknown): Promise<T> {
  const headers: Record<string,string> = {'Accept':'application/json'};
  if (metodo!=='GET') {
    const csrf=await resposta<{token:string;cabecalho:string}>(await fetch('/api/autenticacao/csrf',{credentials:'same-origin',cache:'no-store'}));
    headers[csrf.cabecalho]=csrf.token;
  }
  let body: BodyInit|undefined;
  if(dados instanceof URLSearchParams){body=dados;headers['Content-Type']='application/x-www-form-urlencoded';}
  else if(dados!==undefined){body=JSON.stringify(dados);headers['Content-Type']='application/json';}
  const r=await fetch('/api'+rota,{method:metodo,headers,body,credentials:'same-origin',cache:'no-store'});
  return resposta<T>(r);
}
export function mensagem(e:unknown){return e instanceof ErroApi?e.message:'Falha de comunicação com o servidor. Verifique a conexão.';}
export async function carregarPaginas<T extends {id:number}>(rota:string):Promise<T[]>{
  const todos:T[]=[];let depois=0;
  for(let pagina=0;pagina<10;pagina++){
    const lote=await api<T[]>(rota+'?depoisDe='+depois+'&limite=100');
    todos.push(...lote);
    if(lote.length<100)return todos;
    depois=lote[lote.length-1].id;
  }
  throw new Error('Limite de registros da interface inicial atingido.');
}

export async function baixarArquivo(rota:string,nome:string):Promise<void>{
  const r=await fetch('/api'+rota,{credentials:'same-origin',cache:'no-store',headers:{Accept:nome.endsWith('.xlsx')?'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet':'text/csv'}});
  if(!r.ok)throw new ErroApi(r.status);
  const url=URL.createObjectURL(await r.blob());
  const a=document.createElement('a');a.href=url;a.download=nome;
  document.body.append(a);a.click();a.remove();
  window.setTimeout(()=>URL.revokeObjectURL(url),1000);
}
