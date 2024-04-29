foo() {
   var a,b,c,d,e,f;
   f = 1;
   b = &f;

   a = &b;
   c = &d;
   e = &c;
   b = *e;

   return 0;
 }
