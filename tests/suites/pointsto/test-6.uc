f() {
  var x,y,p,q,r,s;
  p = &x;
  r = &p;
  q = &y;
  s = &q;
  r = s;
  return 0;
}
