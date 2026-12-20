// Called only in the remote top-level document. No values from page inputs leave this function.
(origin,account)=>{
  if(window!==window.top || location.origin!==origin || location.protocol!=='https:')return 'stop'
  if(document.querySelector('a[href*="/logout"],form[action*="/logout"]'))return 'member'
  const loginPath=/^\/(?:login|sign-in|signin)(?:\.php)?\/?$/i
  if(!loginPath.test(location.pathname)){
    return [...document.links].some(a=>a.origin===origin && loginPath.test(a.pathname))?'guest':'none'
  }
  const visible=el=>el && !el.disabled && !el.readOnly && el.getClientRects().length>0
  const forms=[...document.forms].filter(f=>f.querySelector('input[type=password]'))
  if(forms.length!==1)return 'none'
  const form=forms[0]
  // A control named 'action' shadows form.action on an HTMLFormElement.
  const attr=name=>Object.getOwnPropertyDescriptor(HTMLFormElement.prototype,name).get.call(form)
  const target=new URL(attr('action'),location.href)
  const loginAction=loginPath.test(target.pathname) || (target.pathname==='/rpc.php'
    && form.querySelector('input[type=hidden][name=action][value=login]'))
  if(attr('method')!=='post' || target.origin!==origin || !loginAction || target.username || target.password
    || (attr('target') && attr('target')!=='_self') || document.querySelector('base[target]'))return 'stop'
  const passwords=form.querySelectorAll('input[type=password]')
  const email=form.querySelector('input[type=email],input[name=email],input[autocomplete=username],input[name=login]')
  const password=passwords[0]
  const submit=form.querySelector('button[type=submit],input[type=submit],button:not([type])')
  if(passwords.length!==1 || !visible(password) || !visible(email) || !visible(submit)
    || email===password || password.autocomplete==='new-password'
    || submit.hasAttribute('formaction') || submit.hasAttribute('formmethod') || submit.hasAttribute('formtarget')
    || email.form!==form || password.form!==form || submit.form!==form
    || document.querySelector('input[autocomplete=one-time-code],input[name*=captcha i],iframe[src*=captcha i]'))return 'stop'
  if(password.value || !['email','text'].includes(email.type)
    || (account && email.value && email.value!==account[0]))return 'stop'
  if(!account)return 'form'
  for(const [input,value] of [[email,account[0]],[password,account[1]]]){
    input.value=value
    input.dispatchEvent(new Event('input',{bubbles:true}))
    input.dispatchEvent(new Event('change',{bubbles:true}))
  }
  if(location.origin!==origin || attr('action')!==target.href || attr('method')!=='post'
    || submit.form!==form || submit.hasAttribute('formaction') || submit.hasAttribute('formmethod')
    || submit.hasAttribute('formtarget') || (attr('target') && attr('target')!=='_self')
    || !form.checkValidity())return 'manual'
  submit.click()
  return 'sent'
}
