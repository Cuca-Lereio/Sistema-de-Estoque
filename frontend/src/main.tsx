import { createRoot } from 'react-dom/client';
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { api, carregarPaginas, ErroApi, mensagem } from './api';
import './estilo.css';
import './portfolio.css';
import Relatorios from './Relatorios';
import CampoSenha from './CampoSenha';
import Auditoria from './Auditoria';
import {CabecalhoPainel, Distribuicao, Icone, Indicador} from './Interface';

type Perfil='ADMINISTRADOR'|'GESTOR'|'OPERADOR';
type Sessao={id:number;login:string;perfil:Perfil};
type Cadastro={id:number;nome:string;ativo:boolean};
type Produto={id:number;sku:string;nome:string;categoriaId:number;fornecedorId:number|null;custoUnitario?:string;saldo:number;estoqueMinimo:number;ativo:boolean};
type Movimento={id:number;produtoId:number;autorId:number;autorNome?:string;tipo:string;quantidade:number;saldoAnterior:number;saldoPosterior:number;justificativa:string;criadoEm:string};
type Usuario=Cadastro&{login:string;perfil:Perfil};
type Painel={produtos:number;unidades:number;alertas:number;valorEstoque?:string};
type Pagina='painel'|'produtos'|'movimentacoes'|'categorias'|'fornecedores'|'usuarios'|'relatorios'|'auditoria';
const rotulos:Record<Pagina,string>={painel:'Visão geral',produtos:'Produtos',movimentacoes:'Movimentações',categorias:'Categorias',fornecedores:'Fornecedores',usuarios:'Usuários',relatorios:'Relatórios',auditoria:'Auditoria'};
const subtitulos:Record<Pagina,string>={painel:'Panorama do estoque e principais indicadores operacionais.',produtos:'Gerencie o catálogo e acompanhe a disponibilidade dos produtos.',movimentacoes:'Registre entradas e saídas e consulte o histórico.',categorias:'Organize os grupos de produtos do estoque.',fornecedores:'Gerencie os fornecedores vinculados ao catálogo.',usuarios:'Gerencie contas e permissões da equipe.',relatorios:'Análises, indicadores e movimentações do estoque.',auditoria:'Consulte as ações e alterações administrativas registradas.'};
const tipos:Record<string,string>={ENTRADA:'Entrada',SAIDA:'Saída',AJUSTE_ENTRADA:'Ajuste de entrada',AJUSTE_SAIDA:'Ajuste de saída'};
const perfis:Record<Perfil,string>={ADMINISTRADOR:'Administrador',GESTOR:'Gestor',OPERADOR:'Operador'};
const dinheiro=(n:string)=>Number(n).toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
const num=(n:number)=>n.toLocaleString('pt-BR');
function MarcaSistema(){return <div className="marca"><img className="marca-icone" src="/assets/marca-estoque.svg" alt="" width="48" height="48"/><div>ESTOQUE<small>GESTÃO OPERACIONAL</small></div></div>}
function Campo({nome,children}:{nome:string;children:ReactNode}){return <label><span>{nome}</span>{children}</label>}
function Vazio({texto='Nenhum registro encontrado.'}:{texto?:string}){return <p className="vazio">{texto}</p>}
function Estado({ativo}:{ativo:boolean}){return <span className={'estado '+(ativo?'ok':'inativo')}>{ativo?'Ativo':'Inativo'}</span>}
function Tabela({colunas,children}:{colunas:string[];children:ReactNode}){return <div className="rolagem"><table><thead><tr>{colunas.map(c=><th key={c} scope="col">{c}</th>)}</tr></thead><tbody>{children}</tbody></table></div>}
function Login({entrar,recado}:{entrar:(s:Sessao)=>void;recado:string}){
  const [login,L]=useState(''),[senha,S]=useState(''),[erro,E]=useState(''),[ocupado,O]=useState(false);
  async function enviar(e:FormEvent){e.preventDefault();if(ocupado)return;O(true);E('');let autenticado=false;try{await api('/autenticacao/login','POST',new URLSearchParams({username:login,password:senha}));autenticado=true;entrar(await api<Sessao>('/autenticacao/eu'));}catch(err){E(err instanceof ErroApi&&err.status===401&&!autenticado?'Usuário ou senha incorretos.':mensagem(err));}finally{S('');O(false);}}
  return <main className="tela-login"><section className="login-info"><MarcaSistema/><h1>Controle cada movimento.</h1><p>Uma visão organizada do estoque, dos produtos e das operações da sua equipe.</p><div className="linha-deco"/><small>GESTÃO · RASTREABILIDADE · SEGURANÇA</small></section><section className="login-form"><form onSubmit={enviar}><p className="sobretitulo">ACESSO RESTRITO</p><h2>Entrar no sistema</h2><p className="suave">Use as credenciais fornecidas pelo administrador.</p><Campo nome="Usuário"><input autoComplete="username" value={login} onChange={e=>L(e.target.value)} required maxLength={80}/></Campo><CampoSenha nome="Senha" valor={senha} alterar={S} desativado={ocupado}/>{(erro||recado)&&<p role="alert" className="erro">{erro||recado}</p>}<button className="primario" disabled={ocupado}>{ocupado?'Entrando…':'Entrar'}</button><small className="suave">Sistema de Estoque · v0.7.1</small></form></section></main>
}
function App(){
  const [sessao,S]=useState<Sessao|null>(null),[iniciando,I]=useState(true),[falha,F]=useState(''),[recado,R]=useState('');
  useEffect(()=>{let ativo=true;api<Sessao>('/autenticacao/eu').then(s=>{if(ativo)S(s)}).catch(e=>{if(ativo&&!(e instanceof ErroApi&&e.status===401))F(mensagem(e))}).finally(()=>{if(ativo)I(false)});return()=>{ativo=false}},[]);
  if(iniciando)return <main className="central">Verificando sessão…</main>;
  if(falha)return <main className="central"><p role="alert">{falha}</p><button onClick={()=>location.reload()}>Tentar novamente</button></main>;
  return sessao?<Sistema sessao={sessao} sair={(expirou=false)=>{R(expirou?'Sua sessão expirou. Entre novamente.':'');S(null)}}/>:<Login recado={recado} entrar={s=>{R('');S(s)}}/>;
}
function Sistema({sessao,sair}:{sessao:Sessao;sair:(expirou?:boolean)=>void}){
  const [pagina,P]=useState<Pagina>('painel'),[versao,V]=useState(0),[erro,E]=useState(''),[aviso,A]=useState<{texto:string;id:number}|null>(null),[ocupado,O]=useState(false),[novoProduto,NP]=useState(0);
  const contador=useRef(0), gravando=useRef(false);
  useEffect(()=>{if(!aviso)return;const timer=window.setTimeout(()=>A(null),4000);return()=>window.clearTimeout(timer)},[aviso]);
  const gestor=sessao.perfil!=='OPERADOR',admin=sessao.perfil==='ADMINISTRADOR';
  const paginas:Pagina[]=['painel','produtos','movimentacoes','categorias','fornecedores',...(admin?['usuarios' as Pagina]:[]),...(gestor?['relatorios' as Pagina]:[]),...(admin?['auditoria' as Pagina]:[])];
  function tratar(e:unknown){A(null);if(e instanceof ErroApi&&e.status===401){sair(true);return;}E(e instanceof Error&&e.message.startsWith('Limite de registros')?e.message:mensagem(e));}
  async function gravar(rota:string,metodo:string,dados?:unknown){if(gravando.current)return false;gravando.current=true;O(true);E('');A(null);try{await api(rota,metodo,dados);const texto=metodo==='DELETE'?'Categoria excluída.':rota==='/movimentacoes'?'Movimentação registrada.':rota.endsWith('/senha')?'Senha redefinida. Sessões revogadas.':metodo==='POST'?'Cadastro realizado.':'Alterações salvas.';A({texto,id:++contador.current});V(v=>v+1);return true;}catch(e){tratar(e);return false;}finally{gravando.current=false;O(false);}}
  async function logout(){if(gravando.current)return;O(true);try{await api('/autenticacao/sair','POST');sair();}catch(e){tratar(e);}finally{O(false);}}
  function navegar(p:Pagina){P(p);E('');A(null);window.scrollTo({top:0,behavior:'instant'});}
  const props={versao,gestor,ocupado,gravar,tratar};
  return <div className="app"><aside><MarcaSistema/><nav aria-label="Menu principal">{paginas.map(p=><button key={p} className={pagina===p?'selecionado':''} aria-current={pagina===p?'page':undefined} disabled={ocupado} onClick={()=>navegar(p)}><Icone nome={p}/>{rotulos[p]}</button>)}</nav><div className="conta"><b>{sessao.login}</b><small>{perfis[sessao.perfil]}</small><button onClick={logout} disabled={ocupado}>Sair do sistema</button></div></aside><main className="conteudo"><header className="cabecalho-pagina"><div><h1>{pagina==='auditoria'?'Auditoria administrativa':rotulos[pagina]}</h1><p className="suave">{subtitulos[pagina]}</p></div><div className="acoes cabecalho-acoes"><button className="secundario icone-botao" aria-label="Atualizar" title="Atualizar" disabled={ocupado} onClick={()=>{E('');A(null);V(v=>v+1)}}><Icone nome="recarregar" tamanho={19}/></button>{pagina==='produtos'&&gestor&&<button className="primario" disabled={ocupado} onClick={()=>NP(v=>v+1)}><Icone nome="mais"/>Novo produto</button>}{pagina==='painel'&&<button className="primario" disabled={ocupado} onClick={()=>navegar('movimentacoes')}><Icone nome="mais"/>Nova movimentação</button>}</div></header>{erro&&<div className="erro mensagem"><p role="alert">{erro}</p><button type="button" aria-label="Fechar aviso de erro" onClick={()=>E('')}>×</button></div>}<div className="area-notificacao" aria-live="polite">{aviso&&<div key={aviso.id} className="sucesso notificacao"><span className="notificacao-icone" aria-hidden="true">✓</span><span role="status">{aviso.texto}</span><button type="button" aria-label="Fechar confirmação" onClick={()=>A(null)}>×</button></div>}</div>{pagina==='painel'?<Visao {...props} navegar={navegar}/>:pagina==='produtos'?<Produtos {...props} novaSolicitacao={novoProduto}/>:pagina==='movimentacoes'?<Movimentos {...props}/>:pagina==='relatorios'?<Relatorios versao={versao} tratar={tratar}/>:pagina==='auditoria'?<Auditoria versao={versao} tratar={tratar}/>:pagina==='usuarios'?<Usuarios {...props} sessao={sessao}/>:<Cadastros key={pagina} {...props} pagina={pagina} podeExcluir={admin&&pagina==='categorias'}/>}<footer>Sistema de Estoque · v0.7.1 · Ambiente de gestão interna</footer></main></div>
}
type Props={versao:number;gestor:boolean;ocupado:boolean;gravar:(r:string,m:string,d?:unknown)=>Promise<boolean>;tratar:(e:unknown)=>void};
function useDados<T>(carregar:()=>Promise<T>,versao:number,tratar:(e:unknown)=>void){
  const [dados,D]=useState<T|null>(null),[carregando,C]=useState(true);
  useEffect(()=>{let ativo=true;C(true);carregar().then(d=>{if(ativo)D(d)}).catch(e=>{if(ativo){D(null);tratar(e)}}).finally(()=>{if(ativo)C(false)});return()=>{ativo=false}},[versao]);
  return {dados,carregando};
}
type Dia={dia:string;entradas:number;saidas:number};
type Resumo={serie:Dia[];categorias:{nome:string;valor:string}[];totalCategorias:number};
function Fluxo({serie}:{serie:Dia[]}){
  const maior=Math.ceil(Math.max(1,...serie.flatMap(d=>[d.entradas,d.saidas]))/4)*4;
  const x=(i:number)=>45+590*i/Math.max(1,serie.length-1);
  const y=(n:number)=>186-n/maior*152;
  return <><div className="legenda-rel"><span><i className="leg-entrada"/>Entradas</span><span><i className="leg-saida"/>Saídas</span></div>
    <svg className="fluxo-linha" viewBox="0 0 660 213" role="img" aria-label="Entradas e saídas no período. Consulte os valores na tabela abaixo.">
      {[0,1,2,3,4].map(i=><g key={i}><line x1="45" x2="638" y1={y(maior*i/4)} y2={y(maior*i/4)} stroke="#e2e9e4"/><text x="38" y={y(maior*i/4)+4} textAnchor="end">{num(maior*i/4)}</text></g>)}
      {(['entradas','saidas'] as const).map((k,j)=>{const pts=serie.map((d,i)=>x(i)+','+y(d[k]));const cor=j?'#83b944':'#215d4d';return <g key={k}><polygon points={x(0)+',186 '+pts.join(' ')+' '+x(serie.length-1)+',186'} fill={cor} opacity=".08"/><polyline points={pts.join(' ')} stroke={cor} fill="none" strokeWidth="2.6"/></g>})}
      {serie.map((d,i)=>(i===0||i===serie.length-1||i%5===0)&&<text key={d.dia} x={x(i)} y="205" textAnchor="middle">{d.dia.slice(8,10)}/{d.dia.slice(5,7)}</text>)}
    </svg><details className="dados-grafico"><summary>Consultar valores diários</summary><Tabela colunas={['Dia','Entradas','Saídas']}>{serie.map(d=><tr key={d.dia}><td>{d.dia.split('-').reverse().join('/')}</td><td>{num(d.entradas)}</td><td>{num(d.saidas)}</td></tr>)}</Tabela></details></>;
}
function Visao(p:Props&{navegar:(p:Pagina)=>void}){
  const {dados,carregando}=useDados(()=>api<Painel>('/painel'),p.versao,p.tratar);
  const produtos=useDados(()=>carregarPaginas<Produto>('/produtos'),p.versao,p.tratar);
  const cats=useDados(()=>carregarPaginas<Cadastro>('/categorias'),p.versao,p.tratar);
  const recentes=useDados(()=>api<Movimento[]>('/movimentacoes?limite=5'),p.versao,p.tratar);
  const [periodo,P]=useState(30);
  const resumo=useDados(()=>{if(!p.gestor)return Promise.resolve(null);const fim=new Intl.DateTimeFormat('sv-SE',{timeZone:'America/Fortaleza',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());const inicio=new Date(fim+'T12:00:00Z');inicio.setUTCDate(inicio.getUTCDate()-periodo+1);return api<Resumo>('/relatorios?inicio='+inicio.toISOString().slice(0,10)+'&fim='+fim+'&limite=1');},p.versao*100+periodo,p.tratar);
  const baixo=(produtos.dados??[]).filter(x=>x.ativo&&x.saldo<=x.estoqueMinimo);
  return <>{carregando&&<p role="status" className="suave">Carregando indicadores…</p>}
    {dados&&<div className="indicadores"><Indicador icone="produtos" titulo="Produtos ativos" valor={num(dados.produtos)}/><Indicador icone="pilha" titulo="Unidades em estoque" valor={num(dados.unidades)}/><Indicador icone="alerta" titulo="Alertas de estoque" valor={num(dados.alertas)} nota="No mínimo ou abaixo" alerta={dados.alertas>0}/>{dados.valorEstoque!==undefined&&<Indicador icone="valor" titulo="Valor do estoque" valor={dinheiro(dados.valorEstoque)} nota="Ao custo atual"/>}</div>}
    {p.gestor&&<div className="paineis-duplos graficos">
      <section className="painel"><CabecalhoPainel titulo="Movimentações de estoque" nota="Entradas e saídas no período." acao={<label className="periodo-controle"><span className="sr">Período do gráfico</span><Icone nome="calendario" tamanho={17}/><select value={periodo} onChange={e=>P(Number(e.target.value))}><option value={7}>Últimos 7 dias</option><option value={30}>Últimos 30 dias</option></select></label>}/>{resumo.carregando?<p role="status" className="vazio">Carregando movimentações…</p>:resumo.dados?.serie.some(d=>d.entradas||d.saidas)?<Fluxo serie={resumo.dados.serie}/>:<Vazio texto="Nenhuma movimentação no período."/>}</section>
      <section className="painel"><CabecalhoPainel titulo="Estoque por categoria" nota="Participação no valor das categorias em destaque." />{resumo.dados?<Distribuicao categorias={resumo.dados.categorias} totalCategorias={resumo.dados.totalCategorias}/>:<Vazio texto={resumo.carregando?'Carregando categorias…':'Valor por categoria indisponível.'}/>}</section>
    </div>}
    <div className="paineis-duplos">
      <section className="painel"><CabecalhoPainel icone="alerta" titulo="Alertas de estoque" nota="Produtos com saldo no mínimo ou abaixo." acao={<button onClick={()=>p.navegar('produtos')}>Ver produtos <Icone nome="direita" tamanho={16}/></button>}/>{produtos.carregando?<p role="status">Carregando…</p>:baixo.length?<Tabela colunas={['Produto','Categoria','Em estoque','Mínimo']}>{baixo.slice(0,8).map(v=><tr key={v.id}><td><b>{v.nome}</b></td><td>{cats.dados?.find(c=>c.id===v.categoriaId)?.nome??'—'}</td><td><span className={'estado '+(v.saldo<v.estoqueMinimo?'critico':'alerta')}>{num(v.saldo)}</span></td><td>{num(v.estoqueMinimo)}</td></tr>)}</Tabela>:<Vazio texto="Nenhum alerta nos registros carregados."/>}</section>
      <section className="painel"><CabecalhoPainel icone="movimentacoes" titulo="Movimentações recentes" nota="Últimas operações registradas no sistema." acao={<button onClick={()=>p.navegar('movimentacoes')}>Ver todas <Icone nome="direita" tamanho={16}/></button>}/>{recentes.carregando?<p role="status">Carregando…</p>:recentes.dados?.length?<Tabela colunas={['Data e hora','Produto','Tipo','Quantidade']}>{recentes.dados.map(m=><tr key={m.id}><td>{new Date(m.criadoEm).toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'})}</td><td>{produtos.dados?.find(v=>v.id===m.produtoId)?.nome??'#'+m.produtoId}</td><td><span className={'estado '+(m.tipo.endsWith('SAIDA')?'tipo-saida':'ok')}>{tipos[m.tipo]??m.tipo}</span></td><td>{m.tipo.endsWith('SAIDA')?'− ':'+ '}{num(m.quantidade)}</td></tr>)}</Tabela>:<Vazio/>}</section>
    </div></>;
}
function Cadastros(p:Props&{pagina:'categorias'|'fornecedores';podeExcluir:boolean}){
  const rota='/'+p.pagina,{dados,carregando}=useDados(()=>carregarPaginas<Cadastro>(rota),p.versao,p.tratar);
  const [edit,X]=useState<Cadastro|null>(null),[nome,N]=useState(''),[ativo,A]=useState(true);
  const [exclusao,Q]=useState<Cadastro|null>(null);
  const dialogo=useRef<HTMLDialogElement>(null), gatilho=useRef<HTMLButtonElement|null>(null), tituloLista=useRef<HTMLHeadingElement>(null);
  useEffect(()=>{if(exclusao&&!dialogo.current?.open)dialogo.current?.showModal();},[exclusao]);
  function fechar(){dialogo.current?.close();}
  function restaurarFoco(){
    Q(null);
    if(gatilho.current?.isConnected)gatilho.current.focus();
    else tituloLista.current?.focus();
  }
  async function excluir(){
    if(!exclusao||p.ocupado)return;
    const removeu=await p.gravar('/categorias/'+exclusao.id,'DELETE');
    if(removeu){
      if(edit?.id===exclusao.id)limpar();
      gatilho.current=null;
    }
    fechar();
  }
  function limpar(){X(null);N('');A(true)}
  async function salvar(e:FormEvent){e.preventDefault();if(await p.gravar(rota+(edit?'/'+edit.id:''),edit?'PUT':'POST',edit?{nome,ativo}:{nome}))limpar()}
  return <>{p.gestor&&<section className="painel"><h2>{edit?'Editar cadastro':'Novo cadastro'}</h2><form onSubmit={salvar} className="form-linha"><fieldset disabled={p.ocupado} className="campos-form"><Campo nome="Nome"><input value={nome} onChange={e=>N(e.target.value)} required maxLength={p.pagina==='categorias'?100:150}/></Campo>{edit&&<Campo nome="Situação"><select value={String(ativo)} onChange={e=>A(e.target.value==='true')}><option value="true">Ativo</option><option value="false">Inativo</option></select></Campo>}<button className="primario" disabled={p.ocupado}>{p.ocupado?'Salvando…':'Salvar'}</button>{edit&&<button type="button" onClick={limpar}>Cancelar</button>}</fieldset></form></section>}<section className="painel"><h2 tabIndex={-1} ref={tituloLista}>Registros</h2>{carregando&&dados===null?<p>Carregando…</p>:dados?.length?<Tabela colunas={['Nome','Situação',...(p.gestor?['Ação']:[])]}>{dados.map(x=><tr key={x.id}><td>{x.nome}</td><td><Estado ativo={x.ativo}/></td>{p.gestor&&<td><div className="acoes"><button disabled={p.ocupado} onClick={()=>{X(x);N(x.nome);A(x.ativo)}}><Icone nome="editar" tamanho={16}/>Editar</button>{p.podeExcluir&&<button className="perigo-secundario" disabled={p.ocupado} aria-label={'Excluir '+x.nome} onClick={e=>{gatilho.current=e.currentTarget;Q(x)}}>Excluir</button>}</div></td>}</tr>)}</Tabela>:<Vazio/>}</section>
  {p.podeExcluir&&<dialog ref={dialogo} className="dialogo-exclusao" aria-labelledby="titulo-exclusao" aria-describedby="texto-exclusao" onCancel={e=>{e.preventDefault();if(!p.ocupado)fechar()}} onClose={restaurarFoco}>
    <div className="cabecalho-texto"><span className="quadrado-icone"><Icone nome="alerta"/></span><div>
      <h2 id="titulo-exclusao">Excluir categoria?</h2>
      <p id="texto-exclusao">A categoria <strong>{exclusao?.nome}</strong> será removida definitivamente. Se houver vínculos, use a opção de desativação.</p>
    </div></div>
    <div className="acoes"><button type="button" autoFocus disabled={p.ocupado} onClick={fechar}>Cancelar</button><button type="button" className="perigo" disabled={p.ocupado} onClick={excluir}>{p.ocupado?'Excluindo…':'Excluir categoria'}</button></div>
  </dialog>}</>
}
function Produtos(p:Props&{novaSolicitacao:number}){
  const {dados,carregando}=useDados(()=>carregarPaginas<Produto>('/produtos'),p.versao,p.tratar);
  const cats=useDados(()=>carregarPaginas<Cadastro>('/categorias'),p.versao,p.tratar);
  const forns=useDados(()=>carregarPaginas<Cadastro>('/fornecedores'),p.versao,p.tratar);
  const [edit,X]=useState<Produto|null>(null),[sku,K]=useState(''),[nome,N]=useState(''),[cat,C]=useState(''),[forn,F]=useState(''),[custo,U]=useState(''),[min,M]=useState('0'),[ativo,A]=useState(true);
  const [aberto,O]=useState(false),[busca,B]=useState(''),[categoria,FC]=useState(''),[fornecedor,FF]=useState(''),[status,FS]=useState(''),[pagina,P]=useState(0),[porPagina,PP]=useState(10);
  const primeiroCampo=useRef<HTMLInputElement>(null),solicitacao=useRef(p.novaSolicitacao);
  function preencher(x:Produto|null){X(x);K(x?.sku??'');N(x?.nome??'');C(x?String(x.categoriaId):'');F(x?.fornecedorId?String(x.fornecedorId):'');U(x?.custoUnitario??'');M(String(x?.estoqueMinimo??0));A(x?.ativo??true)}
  useEffect(()=>{if(solicitacao.current!==p.novaSolicitacao){solicitacao.current=p.novaSolicitacao;preencher(null);O(true);window.scrollTo({top:0,behavior:'instant'});requestAnimationFrame(()=>primeiroCampo.current?.focus());}},[p.novaSolicitacao]);
  async function salvar(e:FormEvent){e.preventDefault();const corpo={sku,nome,categoriaId:Number(cat),fornecedorId:forn?Number(forn):null,custoUnitario:custo,estoqueMinimo:Number(min)};if(await p.gravar('/produtos'+(edit?'/'+edit.id:''),edit?'PUT':'POST',edit?{...corpo,ativo}:corpo)){preencher(null);O(false);}}
  const todos=dados??[];
  const catNome=new Map(cats.dados?.map(c=>[c.id,c.nome]));
  const fornNome=new Map(forns.dados?.map(f=>[f.id,f.nome]));
  const situacao=(x:Produto)=>!x.ativo?'Inativo':x.saldo<x.estoqueMinimo?'Estoque crítico':x.saldo===x.estoqueMinimo?'Estoque mínimo':'Ativo';
  const classe=(x:Produto)=>!x.ativo?'inativo':x.saldo<x.estoqueMinimo?'critico':x.saldo===x.estoqueMinimo?'alerta':'ok';
  const consulta=busca.trim().toLocaleLowerCase('pt-BR');
  const filtrados=todos.filter(x=>(x.nome+' '+x.sku+' '+(x.fornecedorId===null?'':fornNome.get(x.fornecedorId)??'')).toLocaleLowerCase('pt-BR').includes(consulta)&&(!categoria||String(x.categoriaId)===categoria)&&(!fornecedor||(x.fornecedorId===null?'sem':String(x.fornecedorId))===fornecedor)&&(!status||situacao(x)===status));
  const paginas=Math.max(1,Math.ceil(filtrados.length/porPagina)),atual=Math.min(pagina,paginas-1);
  const linhas=filtrados.slice(atual*porPagina,(atual+1)*porPagina);
  function editar(x:Produto){preencher(x);O(true);window.scrollTo({top:0,behavior:'instant'});requestAnimationFrame(()=>primeiroCampo.current?.focus());}
  return <>
    {p.gestor&&aberto&&<section className="painel"><CabecalhoPainel titulo={edit?'Editar produto':'Novo produto'}/><form onSubmit={salvar} className="grade-form"><Campo nome="SKU"><input ref={primeiroCampo} required maxLength={60} value={sku} onChange={e=>K(e.target.value)}/></Campo><Campo nome="Nome"><input required maxLength={150} value={nome} onChange={e=>N(e.target.value)}/></Campo><Campo nome="Categoria"><select required value={cat} onChange={e=>C(e.target.value)}><option value="">Selecionar</option>{cats.dados?.filter(x=>x.ativo).map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select></Campo><Campo nome="Fornecedor"><select value={forn} onChange={e=>F(e.target.value)}><option value="">Sem fornecedor</option>{forns.dados?.filter(x=>x.ativo).map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select></Campo><Campo nome="Custo unitário (R$)"><input type="number" step="0.01" min="0" max="999999999999.99" required value={custo} onChange={e=>U(e.target.value)}/></Campo><Campo nome="Estoque mínimo"><input type="number" min="0" max="1000000000" step="1" required value={min} onChange={e=>M(e.target.value)}/></Campo>{edit&&<Campo nome="Situação"><select value={String(ativo)} onChange={e=>A(e.target.value==='true')}><option value="true">Ativo</option><option value="false">Inativo</option></select></Campo>}<div className="acoes"><button className="primario" disabled={p.ocupado}>{p.ocupado?'Salvando…':'Salvar produto'}</button><button type="button" disabled={p.ocupado} onClick={()=>{preencher(null);O(false)}}>Cancelar</button></div></form></section>}
    {dados&&<div className="indicadores"><Indicador icone="produtos" titulo="Total de produtos" valor={num(todos.length)} nota="No catálogo"/><Indicador icone="pilha" titulo="Produtos ativos" valor={num(todos.filter(x=>x.ativo).length)} /><Indicador icone="alerta" titulo="Estoque crítico" valor={num(todos.filter(x=>x.ativo&&x.saldo<x.estoqueMinimo).length)} nota="Abaixo do mínimo"/><Indicador icone="fornecedores" titulo="Fornecedores vinculados" valor={num(new Set(todos.flatMap(x=>x.fornecedorId===null?[]:[x.fornecedorId])).size)}/></div>}
    <section className="painel filtros-catalogo" aria-label="Filtros do catálogo">
      <label className="campo-busca"><span className="sr">Buscar produto</span><Icone nome="busca" tamanho={19}/><input placeholder="Buscar por SKU, produto ou fornecedor" value={busca} maxLength={100} onChange={e=>{B(e.target.value);P(0)}}/></label>
      <Campo nome="Categoria"><select value={categoria} onChange={e=>{FC(e.target.value);P(0)}}><option value="">Todas as categorias</option>{cats.dados?.map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select></Campo>
      <Campo nome="Status"><select value={status} onChange={e=>{FS(e.target.value);P(0)}}><option value="">Todos os status</option>{['Ativo','Estoque mínimo','Estoque crítico','Inativo'].map(x=><option key={x}>{x}</option>)}</select></Campo>
      <Campo nome="Fornecedor"><select value={fornecedor} onChange={e=>{FF(e.target.value);P(0)}}><option value="">Todos os fornecedores</option><option value="sem">Sem fornecedor</option>{forns.dados?.map(x=><option key={x.id} value={x.id}>{x.nome}</option>)}</select></Campo>
      <button className="botao-claro" onClick={()=>{B('');FC('');FF('');FS('');P(0)}}><Icone nome="filtro" tamanho={17}/>Limpar filtros</button>
    </section>
    <section className="painel catalogo">
      <CabecalhoPainel titulo="Catálogo de produtos" nota={dados?num(filtrados.length)+(filtrados.length===1?' produto encontrado':' produtos encontrados'):undefined}/>
      {carregando&&!dados?<p role="status" className="vazio">Carregando produtos…</p>:linhas.length?<Tabela colunas={['SKU','Produto','Categoria','Fornecedor','Saldo','Estoque mín.',...(p.gestor?['Custo unitário']:[]),'Status',...(p.gestor?['Ações']:[])]}>{linhas.map(x=><tr key={x.id}><td className="mono">{x.sku}</td><td><span className="nome-item"><Icone nome="produtos" tamanho={17}/><b>{x.nome}</b></span></td><td>{catNome.get(x.categoriaId)??'—'}</td><td>{x.fornecedorId===null?'—':fornNome.get(x.fornecedorId)??'—'}</td><td><span className={'estado '+classe(x)}>{num(x.saldo)}</span></td><td>{num(x.estoqueMinimo)}</td>{p.gestor&&<td className="valor-tabela">{x.custoUnitario===undefined?'—':dinheiro(x.custoUnitario)}</td>}<td><span className={'estado '+classe(x)}>{situacao(x)}</span></td>{p.gestor&&<td><button className="icone-botao" aria-label={'Editar '+x.nome} title={'Editar '+x.nome} disabled={p.ocupado} onClick={()=>editar(x)}><Icone nome="editar" tamanho={17}/></button></td>}</tr>)}</Tabela>:<Vazio texto={dados?'Nenhum produto corresponde aos filtros.':'Produtos indisponíveis.'}/>}
      {dados&&<div className="paginacao"><label>Por página<select value={porPagina} onChange={e=>{PP(Number(e.target.value));P(0)}}>{[10,20,50].map(n=><option key={n}>{n}</option>)}</select></label><div className="acoes"><button disabled={atual===0} onClick={()=>P(atual-1)} aria-label="Página anterior">‹</button><span className="pagina-atual" aria-live="polite">{atual+1} de {paginas}</span><button disabled={atual+1>=paginas} onClick={()=>P(atual+1)} aria-label="Próxima página">›</button></div></div>}
    </section>
  </>;
}
function Movimentos(p:Props){
  const produtos=useDados(()=>carregarPaginas<Produto>('/produtos'),p.versao,p.tratar);
  const [antes,A]=useState(0),[pilha,H]=useState<number[]>([]),[produto,D]=useState(''),[tipo,T]=useState('ENTRADA'),[q,Q]=useState('1'),[motivo,M]=useState(''),[chave,K]=useState(()=>crypto.randomUUID());
  const [lista,L]=useState<Movimento[]>([]),[carregando,C]=useState(true);
  useEffect(()=>{let ativo=true;C(true);api<Movimento[]>('/movimentacoes?limite=50&antesDe='+antes).then(d=>{if(ativo)L(d)}).catch(e=>{if(ativo){L([]);p.tratar(e)}}).finally(()=>{if(ativo)C(false)});return()=>{ativo=false}},[p.versao,antes]);
  function mudar(f:()=>void){f();K(crypto.randomUUID())}
  async function salvar(e:FormEvent){e.preventDefault();if(await p.gravar('/movimentacoes','POST',{operacaoId:chave,produtoId:Number(produto),tipo,quantidade:Number(q),justificativa:motivo})){K(crypto.randomUUID());M('');Q('1');A(0);H([])}}
  return <><section className="painel"><h2>Registrar movimentação</h2><form className="grade-form form-movimento" onSubmit={salvar}><fieldset disabled={p.ocupado} className="campos-form"><Campo nome="Produto"><select required value={produto} onChange={e=>mudar(()=>D(e.target.value))}><option value="">Selecionar produto</option>{produtos.dados?.filter(x=>x.ativo).map(x=><option key={x.id} value={x.id}>{x.sku} · {x.nome} ({x.saldo})</option>)}</select></Campo><Campo nome="Tipo"><select value={tipo} onChange={e=>mudar(()=>T(e.target.value))}>{Object.entries(tipos).filter(([k])=>p.gestor||!k.startsWith('AJUSTE')).map(([k,v])=><option value={k} key={k}>{v}</option>)}</select></Campo><Campo nome="Quantidade"><input type="number" step="1" min="1" max="1000000000" required value={q} onChange={e=>mudar(()=>Q(e.target.value))}/></Campo><Campo nome="Justificativa"><textarea rows={2} required maxLength={500} value={motivo} onChange={e=>mudar(()=>M(e.target.value))}/></Campo><div className="acoes"><button className="primario" disabled={p.ocupado}>{p.ocupado?'Registrando…':'Registrar'}</button></div></fieldset></form></section><section className="painel"><h2>Histórico de movimentações</h2>{carregando?<p>Carregando…</p>:lista.length?<Tabela colunas={['Data','Produto','Tipo','Qtd.','Saldo antes → depois','Autor','Justificativa']}>{lista.map(x=><tr key={x.id}><td>{new Date(x.criadoEm).toLocaleString('pt-BR')}</td><td>{produtos.dados?.find(a=>a.id===x.produtoId)?.nome??'#'+x.produtoId}</td><td><span className={'estado '+(x.tipo.startsWith('AJUSTE')?'tipo-ajuste':x.tipo==='ENTRADA'?'ok':'tipo-saida')}>{tipos[x.tipo]??x.tipo}</span></td><td>{x.quantidade}</td><td>{x.saldoAnterior} → {x.saldoPosterior}</td><td>{x.autorNome??'#'+x.autorId}</td><td className="quebra">{x.justificativa}</td></tr>)}</Tabela>:<Vazio/>}<div className="acoes"><button disabled={!pilha.length||carregando} onClick={()=>{A(pilha[pilha.length-1]);H(v=>v.slice(0,-1))}}>Anterior</button><button disabled={lista.length<50||carregando} onClick={()=>{H(v=>[...v,antes]);A(lista[lista.length-1].id)}}>Próxima</button></div></section></>
}
function Usuarios(p:Props&{sessao:Sessao}){
  const {dados,carregando}=useDados(()=>carregarPaginas<Usuario>('/admin/usuarios'),p.versao,p.tratar);
  const [nome,N]=useState(''),[login,L]=useState(''),[senha,S]=useState(''),[perfil,P]=useState<Perfil>('OPERADOR'),[edit,E]=useState<Usuario|null>(null),[ativo,A]=useState(true),[novaSenha,NS]=useState('');
  async function criar(e:FormEvent){e.preventDefault();if(await p.gravar('/admin/usuarios','POST',{nome,login,senha,perfil})){N('');L('');S('');P('OPERADOR')}}
  async function salvar(e:FormEvent){e.preventDefault();if(edit&&await p.gravar('/admin/usuarios/'+edit.id,'PATCH',{perfil,ativo})){E(null);P('OPERADOR')}}
  async function redefinir(e:FormEvent){e.preventDefault();if(edit&&await p.gravar('/admin/usuarios/'+edit.id+'/senha','PUT',{senha:novaSenha}))NS('')}
  return <><section className="painel"><h2>{edit?'Editar acesso de '+edit.login:'Cadastrar usuário'}</h2><form className="grade-form" onSubmit={edit?salvar:criar}>{!edit&&<><Campo nome="Nome"><input required maxLength={150} value={nome} onChange={e=>N(e.target.value)}/></Campo><Campo nome="Login"><input required minLength={3} maxLength={80} value={login} onChange={e=>L(e.target.value)}/></Campo><Campo nome="Senha inicial"><input type="password" autoComplete="new-password" required minLength={12} maxLength={72} value={senha} onChange={e=>S(e.target.value)}/></Campo></>}<Campo nome="Perfil"><select value={perfil} onChange={e=>P(e.target.value as Perfil)}>{Object.entries(perfis).map(([k,v])=><option value={k} key={k}>{v}</option>)}</select></Campo>{edit&&<Campo nome="Situação"><select value={String(ativo)} onChange={e=>A(e.target.value==='true')}><option value="true">Ativo</option><option value="false">Inativo</option></select></Campo>}<div className="acoes"><button className="primario" disabled={p.ocupado}>{p.ocupado?'Salvando…':'Salvar'}</button>{edit&&<button type="button" onClick={()=>{E(null);NS('');P('OPERADOR')}}>Cancelar</button>}</div></form>{edit&&<form className="form-linha" onSubmit={redefinir}><Campo nome="Redefinir senha"><input type="password" autoComplete="new-password" required minLength={12} maxLength={72} value={novaSenha} onChange={e=>NS(e.target.value)}/></Campo><button disabled={p.ocupado}>Redefinir e revogar sessões</button></form>}</section><section className="painel"><h2>Usuários cadastrados</h2>{carregando&&dados===null?<p>Carregando…</p>:dados?.length?<Tabela colunas={['Nome','Login','Perfil','Situação','Ação']}>{dados.map(x=><tr key={x.id}><td>{x.nome}</td><td>{x.login}</td><td>{perfis[x.perfil]}</td><td><Estado ativo={x.ativo}/></td><td>{x.id===p.sessao.id?'Minha conta':<button onClick={()=>{E(x);P(x.perfil);A(x.ativo);S('');NS('')}}>Editar</button>}</td></tr>)}</Tabela>:<Vazio/>}</section></>
}
createRoot(document.getElementById('root')!).render(<App/>);
