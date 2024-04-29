f() {
  var p,q,r,s,t,u;
  p = alloc 1;
  q = alloc 2;
  p = q;
  r = &p;
  s = alloc 3;
  *r = s;
  t = &s;
  u = *t;
  return 0;
}
