f() {
  var a,b,c,d,e;

  d = 1;
  e = 2;
  b = &e;

  c = &d;
  a = &b;
  *a = c;

  return 0;
}
